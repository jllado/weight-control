package com.jllado.weightcontrol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.TreeMap;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class ExerciseEstimatePresetsMigrationTest {
    @Container private static final MariaDBContainer<?> DATABASE = new MariaDBContainer<>("mariadb:11.8").withDatabaseName("exercise_presets");

    @Test void seedsOnlyReviewedEstimatesAndPreservesSavedWorkoutAndPlanTargets() throws Exception {
        flyway("140").migrate();
        try (var connection = DATABASE.createConnection(""); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                insert into exercises (name, description, exercise_type, tracking_mode, primary_muscle_group) values
                ('Side plank — left','Hold','TRAINING','SECONDS','CORE'), ('Side plank — right','Hold','TRAINING','SECONDS','CORE'),
                ('Side plank hip dips — left','Dip','TRAINING','REPS','CORE'), ('Side plank hip dips — right','Dip','TRAINING','REPS','CORE'),
                ('Side jackknife crunches — left','Crunch','TRAINING','REPS','CORE'), ('Side jackknife crunches — right','Crunch','TRAINING','REPS','CORE'),
                ('World''s Greatest Stretch','Move','WARM_UP','REPS',null), ('Alternating side lunges','Move','WARM_UP','REPS',null),
                ('Prone press-up','Move','WARM_UP','REPS',null), ('Supine lower-back press','Move','WARM_UP','REPS',null),
                ('Deep squat hold','Hold','STRETCHING','SECONDS',null), ('Double knee-to-chest circles','Hold','STRETCHING','SECONDS',null)
                """);
            statement.executeUpdate("update exercises set name = 'Renamed curl' where built_in_image_key = 'dumbbell-curl'");
            statement.executeUpdate("update exercises set estimated_seconds_per_set = 150 where name = 'Squat'");
            statement.executeUpdate("""
                insert into users (email, typical_calories_saturday, typical_calories_sunday, typical_calories_monday,
                    typical_calories_tuesday, typical_calories_wednesday, typical_calories_thursday, typical_calories_friday)
                values ('exercise-presets@example.com', 2500, 2500, 2500, 2500, 2500, 2500, 2500)
                """);
            String targets = "[{\"exerciseName\":\"Side plank — left\",\"segments\":[{\"durationSeconds\":30}]}]";
            try (var plan = connection.prepareStatement("""
                insert into workout_plans (user_id,start_date,review_date,days_json,created_at,updated_at,update_token)
                values (1,'2026-12-01','2026-12-10',?,now(),now(),uuid())
                """);
                 var workout = connection.prepareStatement("""
                insert into workouts (user_id,workout_date,session_reference,planned_targets_json)
                values (1,'2026-12-01',uuid(),?)
                """)) {
                plan.setString(1, targets);
                plan.executeUpdate();
                workout.setString(1, targets);
                workout.executeUpdate();
            }
            statement.executeUpdate("insert into workout_lines (workout_id, exercise_id, position, exercise_duration_seconds) select 1,id,0,33 from exercises where name = 'Side plank — left'");
            statement.executeUpdate("insert into workout_segments (workout_line_id, position, duration_seconds) values (1,0,30)");

            flyway("141").migrate();

            var expected = Map.of(
                60, Set.of("All-fours rotation", "Behind-the-back chest stretch", "Child's pose stretch", "Cross-body shoulder stretch",
                    "Deep squat hold", "Double knee-to-chest circles", "Floor sit-to-stand without hands", "Knee-to-chest stretch",
                    "Kneeling hip flexor stretch", "Lying spinal twist", "Lying straight-leg hold", "Overhead triceps stretch",
                    "Seated 90/90 hip stretch", "Side jackknife crunches — left", "Side jackknife crunches — right", "Side plank hip dips — left",
                    "Side plank hip dips — right", "Side plank — left", "Side plank — right", "Standing forward fold", "Supine knees side to side",
                    "Supine lower-back press", "Table hamstring stretch", "Table-supported shoulder stretch", "Wall calf stretch", "Wrist extensor stretch"),
                90, Set.of("Abdominal crunch", "Band pull-aparts", "Lateral shoulder raise", "Plank", "Prone press-up", "Renamed curl",
                    "Resistance-band shoulder pass-through", "Wall sit"),
                120, Set.of("Alternating side lunges", "Banded hip abduction", "Box step-up", "Cat-cow", "Dead bug", "Hip thrust",
                    "Overhead press", "Pull-up", "Push-up", "Roman chair back extension", "Suspension chest press", "Weighted dip", "World's Greatest Stretch"),
                150, Set.of("Dumbbell walking lunges", "Squat"),
                180, Set.of("McGill Big Three"));
            var actual = new TreeMap<Integer, Set<String>>();
            try (var rows = statement.executeQuery("select name, estimated_seconds_per_set from exercises where estimated_seconds_per_set is not null")) {
                while (rows.next()) actual.computeIfAbsent(rows.getInt(2), ignored -> new HashSet<>()).add(rows.getString(1));
            }
            assertEquals(expected, actual);
            try (var rows = statement.executeQuery("""
                select p.days_json, w.planned_targets_json, l.exercise_duration_seconds, s.duration_seconds
                from workout_plans p join workouts w on p.user_id = w.user_id join workout_lines l on l.workout_id = w.id
                join workout_segments s on s.workout_line_id = l.id
                """)) {
                assertTrue(rows.next());
                assertEquals(targets, rows.getString(1));
                assertEquals(targets, rows.getString(2));
                assertEquals(33, rows.getInt(3));
                assertEquals(30, rows.getInt(4));
            }
        }
    }

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword())
            .locations("classpath:db/migration").target(target).load();
    }
}
