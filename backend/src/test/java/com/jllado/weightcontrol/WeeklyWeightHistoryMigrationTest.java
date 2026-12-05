package com.jllado.weightcontrol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class WeeklyWeightHistoryMigrationTest {
    @Container private static final MariaDBContainer<?> DATABASE = new MariaDBContainer<>("mariadb:11.8");
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void addsOnlyProvableDatedHistoryAcrossContiguousFrozenWeeksForTheSameOwner() throws Exception {
        flyway("141").migrate();
        LocalDate november7 = LocalDate.parse("2026-11-07");
        var originals = new ArrayList<ObjectNode>();
        try (var conn = DATABASE.createConnection(""); var sql = conn.createStatement()) {
            for (int user = 1; user <= 6; user++) {
                sql.executeUpdate("""
                    insert into users (id,email,typical_calories_saturday,typical_calories_sunday,typical_calories_monday,
                        typical_calories_tuesday,typical_calories_wednesday,typical_calories_thursday,typical_calories_friday)
                    values (%d,'user%d@example.com',2000,2000,2000,2000,2000,2000,2000)
                    """.formatted(user, user));
            }
            // The first report's follow-up is the following period's only measurement.
            for (int user : List.of(1, 2, 4, 5, 6)) {
                ObjectNode witness = report(november7.minusWeeks(1), 0, 0);
                witness.withObject("/outcomes").putObject("weight").put("measuredDate", "2026-11-07").put("weightKg", 69.8);
                save(conn, user, witness, user == 5 ? "2026-12-01" : "2026-11-09", originals);
            }
            for (int user = 1; user <= 6; user++) {
                if (user != 2) {
                    var history = report(november7.plusWeeks(1), 0, user == 4 ? 2 : 1);
                    // November 21 is the new report start and cannot explain the earlier week's average.
                    history.withObject("/outcomes").putObject("weight").put("measuredDate", "2026-11-21").put("weightKg", 69.8);
                    save(conn, user, history, "2026-11-23", originals);
                }
                var target = report(november7.plusWeeks(2), 1, 0);
                target.withObject("/progress/currentPeriod/weight").put("weightKg", 72.0);
                if (user == 6) {
                    target.withObject("/outcomes").putObject("priorWeight").put("measuredDate", "2026-11-07").put("weightKg", 69.8);
                }
                save(conn, user, target, "2026-11-28", originals);
            }
        }

        flyway("142").migrate();

        try (var conn = DATABASE.createConnection(""); var sql = conn.createStatement();
             var rows = sql.executeQuery("select user_id, friday_date, snapshot_json from weekly_summaries order by id")) {
            int index = 0;
            while (rows.next()) {
                ObjectNode after = (ObjectNode) JSON.readTree(rows.getString("snapshot_json"));
                if (rows.getLong("user_id") == 1 && rows.getString("friday_date").equals("2026-11-27")) {
                    var evidence = after.remove("weeklyWeightHistory").path("priorWeight");
                    assertEquals("2026-11-07", evidence.path("measuredDate").asText());
                    assertEquals(0, new BigDecimal("69.80").compareTo(evidence.path("weightKg").decimalValue()));
                } else {
                    assertFalse(after.has("weeklyWeightHistory"));
                }
                assertEquals(originals.get(index++), after);
            }
            assertEquals(originals.size(), index);
        }
        assertEquals(0, flyway("142").migrate().migrationsExecuted);
    }

    private ObjectNode report(LocalDate start, int count, int previousCount) {
        var report = JSON.createObjectNode().put("schemaVersion", 13).put("periodStart", start.toString())
            .put("fridayDate", start.plusDays(6).toString()).put("customFrozenField", "kept");
        var progress = report.putObject("progress");
        period(progress.putObject("currentPeriod"), start, count);
        period(progress.putObject("previousComparablePeriod"), start.minusWeeks(1), previousCount);
        return report;
    }

    private void period(ObjectNode period, LocalDate start, int count) {
        period.put("startDate", start.toString()).put("endDate", start.plusDays(6).toString());
        if (count == 0) period.putNull("weight");
        else period.putObject("weight").put("measurementCount", count).put("weightKg", 69.8);
    }

    private void save(Connection conn, int user, ObjectNode report, String savedDate, List<ObjectNode> originals) throws Exception {
        try (var insert = conn.prepareStatement("insert into weekly_summaries(user_id,friday_date,snapshot_json,created_at) values (?,?,?,?)")) {
            insert.setInt(1, user);
            insert.setString(2, report.path("fridayDate").asText());
            insert.setString(3, report.toString());
            insert.setString(4, savedDate);
            insert.executeUpdate();
            originals.add(report);
        }
    }

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword()).target(target).load();
    }
}
