package db.migration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Recover dated comparisons using only evidence already archived when each report was saved. */
public class V142__capture_archived_weekly_weight_history extends BaseJavaMigration {
    private record Reading(LocalDate date, BigDecimal weight) { }

    @Override
    public void migrate(Context context) throws Exception {
        var mapper = new ObjectMapper();
        var archives = new HashMap<Long, ArchivedWeights>();
        var connection = context.getConnection();
        try (var select = connection.createStatement();
             var rows = select.executeQuery("select id, user_id, snapshot_json from weekly_summaries order by user_id, created_at, id");
             var update = connection.prepareStatement("""
                 update weekly_summaries set snapshot_json = json_set(snapshot_json, '$.weeklyWeightHistory',
                     json_object('priorWeight', json_object('measuredDate', ?, 'weightKg', cast(? as decimal(6,2))))) where id = ?
                 """)) {
            while (rows.next()) {
                var report = mapper.readTree(rows.getString("snapshot_json"));
                var archive = archives.computeIfAbsent(rows.getLong("user_id"), ignored -> new ArchivedWeights());
                var prior = archive.addReport(report);
                if (prior != null) {
                    update.setString(1, prior.date().toString());
                    update.setBigDecimal(2, prior.weight());
                    update.setLong(3, rows.getLong("id"));
                    update.executeUpdate();
                }
            }
        }
    }

    private static class ArchivedWeights {
        private record Period(LocalDate start, int count, BigDecimal average) { }
        private final Map<LocalDate, Period> periodsByEnd = new HashMap<>();
        private final NavigableMap<LocalDate, Set<BigDecimal>> readings = new TreeMap<>();

        Reading addReport(JsonNode report) {
            var progress = report.path("progress");
            var current = progress.path("currentPeriod");
            var previous = progress.path("previousComparablePeriod");
            rememberPeriod(current);
            rememberPeriod(previous);
            rememberReading(report.at("/outcomes/weight"));
            var prior = rememberReading(report.at("/outcomes/priorWeight"));
            if (report.has("weeklyWeightHistory") || !current.path("weight").hasNonNull("weightKg") || !previous.path("weight").isNull()) return null;

            var start = LocalDate.parse(report.get("periodStart").asText());
            if (prior != null && prior.date().isBefore(start)) return null; // Already usable in this report.
            var period = periodsByEnd.get(start.minusDays(1));
            while (period != null) {
                var dated = readings.subMap(period.start(), true, start, false);
                if (period.count() != 0) {
                    if (period.count() != 1 || dated.size() != 1) return null;
                    var found = dated.firstEntry();
                    if (!found.getValue().equals(Set.of(period.average().stripTrailingZeros()))) return null;
                    return new Reading(found.getKey(), period.average());
                }
                if (!dated.isEmpty()) return null; // The frozen sources disagree about this empty week.
                start = period.start();
                period = periodsByEnd.get(start.minusDays(1));
            }
            return null;
        }

        private void rememberPeriod(JsonNode node) {
            if (!node.has("weight")) return;
            var weight = node.get("weight");
            var start = LocalDate.parse(node.get("startDate").asText());
            var end = LocalDate.parse(node.get("endDate").asText());
            periodsByEnd.put(end, weight.isNull() ? new Period(start, 0, null)
                : new Period(start, weight.get("measurementCount").asInt(), weight.get("weightKg").decimalValue()));
        }

        private Reading rememberReading(JsonNode node) {
            if (!node.hasNonNull("weightKg")) return null;
            var reading = new Reading(LocalDate.parse(node.get("measuredDate").asText()), node.get("weightKg").decimalValue().stripTrailingZeros());
            readings.computeIfAbsent(reading.date(), ignored -> new HashSet<>()).add(reading.weight());
            return reading;
        }
    }
}
