package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.api.dto.BetaRecordsDtos.*;
import com.jllado.weightcontrol.domain.RoutineCadence;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BetaRecordsRepository {
    private final JdbcTemplate jdbc;

    public BetaRecordsRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private RoutineChoice routine(ResultSet row, int index) throws SQLException {
        return new RoutineChoice(row.getString("routine_key"), row.getString("name"),
            RoutineCadence.valueOf(row.getString("frequency")), row.getBoolean("selected"));
    }

    public List<RoutineChoice> routines(long userId, LocalDate through) {
        return jdbc.query("""
            select r.routine_key, r.name, c.frequency, c.selected from beta_routines r
            join beta_routine_changes c on c.user_id = r.user_id and c.routine_key = r.routine_key
            where r.user_id = ? and c.effective_date = (
                select max(v.effective_date) from beta_routine_changes v
                where v.user_id = r.user_id and v.routine_key = r.routine_key and v.effective_date <= ?
            ) order by r.name, r.routine_key
            """, this::routine, userId, through);
    }

    public List<RoutineChange> changes(long userId, LocalDate through) {
        return jdbc.query("""
            select routine_key, effective_date, frequency, selected from beta_routine_changes
            where user_id = ? and effective_date <= ? order by routine_key, effective_date
            """, (row, i) -> new RoutineChange(row.getString(1), row.getObject(2, LocalDate.class),
                RoutineCadence.valueOf(row.getString(3)), row.getBoolean(4)), userId, through);
    }

    public Optional<RoutineChoice> routine(long userId, String key, LocalDate date) {
        return jdbc.query("""
            select r.routine_key, r.name, c.frequency, c.selected from beta_routines r
            join beta_routine_changes c on c.user_id = r.user_id and c.routine_key = r.routine_key
            where r.user_id = ? and r.routine_key = ? and c.effective_date <= ?
            order by c.effective_date desc limit 1
            """, this::routine, userId, key, date).stream().findFirst();
    }

    public void saveRoutine(long userId, String key, LocalDate date, RoutineChoice choice) {
        Optional<RoutineChoice> prior = routine(userId, key, date);
        jdbc.update("""
            insert into beta_routines (user_id, routine_key, name) values (?, ?, ?)
            on duplicate key update name = values(name)
            """, userId, key, choice.name().strip());
        if (prior.isPresent() && prior.get().frequency() == choice.frequency() && prior.get().selected().equals(choice.selected())) return;
        jdbc.update("""
            insert into beta_routine_changes (user_id, routine_key, effective_date, frequency, selected) values (?, ?, ?, ?, ?)
            on duplicate key update frequency = values(frequency), selected = values(selected)
            """, userId, key, date, choice.frequency().name(), choice.selected());
    }

    public List<CheckIn> checkIns(long userId, LocalDate through) {
        return jdbc.query("""
            select routine_key, record_date, frequency from beta_check_ins
            where user_id = ? and record_date <= ? order by record_date, routine_key
            """, (row, i) -> new CheckIn(row.getString(1), row.getObject(2, LocalDate.class), RoutineCadence.valueOf(row.getString(3))), userId, through);
    }

    public Optional<LocalDate> firstCheckIn(long userId, String key, RoutineCadence cadence, LocalDate start, LocalDate end) {
        return jdbc.query("""
            select record_date from beta_check_ins where user_id = ? and routine_key = ? and frequency = ? and record_date between ? and ?
            order by record_date limit 1
            """, (row, i) -> row.getObject(1, LocalDate.class), userId, key, cadence.name(), start, end).stream().findFirst();
    }

    public void addCheckIn(long userId, String key, RoutineCadence cadence, LocalDate date) {
        jdbc.update("""
            insert into beta_check_ins (user_id, routine_key, frequency, record_date) values (?, ?, ?, ?)
            on duplicate key update frequency = values(frequency)
            """, userId, key, cadence.name(), date);
    }

    public void removeCheckIns(long userId, String key, RoutineCadence cadence, LocalDate start, LocalDate through) {
        jdbc.update("delete from beta_check_ins where user_id = ? and routine_key = ? and frequency = ? and record_date between ? and ?",
            userId, key, cadence.name(), start, through);
    }

    public List<WeightReading> weights(long userId, LocalDate through) {
        return jdbc.query("""
            select record_date, weight, body_fat, muscle_mass from beta_weights
            where user_id = ? and record_date <= ? order by record_date
            """, (row, i) -> new WeightReading(row.getObject(1, LocalDate.class), row.getBigDecimal(2), row.getBigDecimal(3),
                row.getBigDecimal(4)), userId, through);
    }

    public void saveWeight(long userId, LocalDate date, WeightRequest weight) {
        jdbc.update("""
            insert into beta_weights (user_id, record_date, weight, body_fat, muscle_mass) values (?, ?, ?, ?, ?)
            on duplicate key update weight = values(weight), body_fat = values(body_fat), muscle_mass = values(muscle_mass)
            """, userId, date, weight.weight(), weight.bodyFat(), weight.muscleMass());
    }

    public void removeWeight(long userId, LocalDate date) {
        jdbc.update("delete from beta_weights where user_id = ? and record_date = ?", userId, date);
    }

    public List<JournalEntry> reflections(long userId, LocalDate through) {
        return jdbc.query("""
            select record_date, journal_text from beta_reflections where user_id = ? and record_date <= ? order by record_date
            """, (row, i) -> new JournalEntry(row.getObject(1, LocalDate.class), row.getString(2)), userId, through);
    }

    public void saveReflection(long userId, LocalDate date, String text) {
        jdbc.update("""
            insert into beta_reflections (user_id, record_date, journal_text) values (?, ?, ?)
            on duplicate key update journal_text = values(journal_text)
            """, userId, date, text);
    }

    public void removeReflection(long userId, LocalDate date) {
        jdbc.update("delete from beta_reflections where user_id = ? and record_date = ?", userId, date);
    }
}
