package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.*;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentWorkoutData;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.UserRepository;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true", "app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example", "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-30-bytes-long"})
class WorkoutTimingPersistenceTest {

    @Test
    void coachRecordingKeyReplaysExactlyOnceAndRejectsChangedWorkout() {
        var user = assessmentOwner();
        var date = LocalDate.of(2026, 8, 20);
        var key = UUID.randomUUID().toString();
        var request = new WorkoutRequest(date, "Actual sauna", List.of(), LocalTime.of(18, 0), 20,
            null, null, null, null, null, null, key, true, List.of(12, 8), List.of(10, 10));

        var created = service.createCoach(user, request);
        saveDailyRating(user, date);
        var replayed = service.createCoach(user, request);

        assertTrue(created.created());
        assertFalse(replayed.created());
        assertEquals(created.workout().getId(), replayed.workout().getId());
        assertEquals(1, jdbc.queryForObject("select count(*) from workouts where user_id = ? and recording_key = ?", Integer.class, user.getId(), key));
        assertEquals(0, replayed.workout().getRevision());
        assertTrue(ratings.findByUserAndWorkoutDate(user, date).isPresent());
        var changed = new WorkoutRequest(date, "Actual sauna", List.of(), LocalTime.of(18, 0), 21,
            null, null, null, null, null, null, key, true, List.of(13, 8), List.of(10, 10));
        var conflict = assertThrows(ResponseStatusException.class, () -> service.createCoach(user, changed));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals(List.of(12, 8), service.requireOwned(user, created.workout().getId()).getSaunaRoundsMinutes());
        var appKey = UUID.randomUUID().toString();
        var appRequest = new WorkoutRequest(date, "App recording", List.of(), null, 8,
            null, null, null, null, null, null, appKey, true, List.of(8), null);
        var appWorkout = service.create(user, appRequest);
        assertEquals(appWorkout.getId(), service.create(user, appRequest).getId());
        assertEquals(1, jdbc.queryForObject("select count(*) from workouts where user_id = ? and recording_key = ?", Integer.class, user.getId(), appKey));
        var appKeyConflict = assertThrows(ResponseStatusException.class, () -> service.createCoach(user,
            new WorkoutRequest(date, "App recording", List.of(), null, 8,
                null, null, null, null, null, null, appKey, true, List.of(8), null)));
        assertEquals(HttpStatus.CONFLICT, appKeyConflict.getStatusCode());
        assertThrows(BadRequestException.class, () -> service.createCoach(user,
            new WorkoutRequest(date, "No key", List.of(), null, 8,
                null, null, null, null, null, null, null, true, List.of(8), null)));
    }

    @Test
    void appRecordingRetryAfterLostResponseRejectsEditedDraftAndCoachKey() {
        var user = assessmentOwner();
        var key = UUID.randomUUID().toString();
        var request = keyedAppSauna(key, "Original", 12);
        var saved = service.create(user, request);

        assertEquals(saved.getId(), service.create(user, request).getId());
        for (var changed : List.of(keyedAppSauna(key, "Edited in manual mode", 12), keyedAppSauna(key, "Original", 14))) {
            var conflict = assertThrows(ResponseStatusException.class, () -> service.create(user, changed));
            assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
            assertEquals("This workout was already saved. Open it in the workout diary to apply your changes.", conflict.getReason());
        }
        var stored = service.requireOwned(user, saved.getId());
        assertEquals("Original", stored.getNote());
        assertEquals(List.of(12), stored.getSaunaRoundsMinutes());
        assertEquals(0, stored.getRevision());
        assertEquals(1, jdbc.queryForObject("select count(*) from workouts where user_id = ?", Integer.class, user.getId()));

        var coachRequest = keyedAppSauna(UUID.randomUUID().toString(), "Coach", 8);
        service.createCoach(user, coachRequest);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.create(user, coachRequest)).getStatusCode());
    }

    @Test
    void oldAppRecordingComparesSavedValuesWithoutChangingItsOriginalEvidence() {
        var user = assessmentOwner();
        var key = UUID.randomUUID().toString();
        var request = keyedAppSauna(key, "Legacy", 10);
        var saved = service.create(user, request);
        jdbc.update("update workouts set app_request_fingerprint = null where id = ?", saved.getId());

        assertEquals(saved.getId(), service.create(user, request).getId());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
            () -> service.create(user, keyedAppSauna(key, "Legacy", 11))).getStatusCode());
        assertNull(jdbc.queryForObject("select app_request_fingerprint from workouts where id = ?", String.class, saved.getId()));

        service.update(user, saved.getId(), keyedAppSauna(key, "Edited after initial save", 10));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.create(user, request)).getStatusCode());
        assertEquals("Edited after initial save", service.requireOwned(user, saved.getId()).getNote());
    }

    @Test
    void appRecordingFromBeforeSaunaFieldsMatchesItsOrderedStrengthSets() {
        var user = assessmentOwner();
        var exercise = exercises.create(new ExerciseRequest("Legacy strength " + UUID.randomUUID(), "Reps",
            ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var first = new WorkoutSegmentRequest(10, null, BigDecimal.valueOf(20), null, null, null, null, null, null);
        var second = new WorkoutSegmentRequest(8, null, BigDecimal.valueOf(25), null, null, null, null, null, null);
        var date = LocalDate.of(2026, 8, 20);
        var key = UUID.randomUUID().toString();
        var request = new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(exercise.getId(), null, null,
            List.of(first, second), null)), null, 12, null, null, null, null, null, null, key);
        var saved = service.create(user, request);
        jdbc.update("update workouts set app_request_fingerprint = null, sauna_rounds_json = null where id = ?", saved.getId());

        assertEquals(saved.getId(), service.create(user, request).getId());
        var reordered = new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(exercise.getId(), null, null,
            List.of(second, first), null)), null, 12, null, null, null, null, null, null, key);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.create(user, reordered)).getStatusCode());
        assertEquals(List.of(10, 8), service.requireOwned(user, saved.getId()).getLines().getFirst().getSegments()
            .stream().map(WorkoutSegment::getRepetitions).toList());
    }

    private WorkoutRequest keyedAppSauna(String key, String note, int minutes) {
        return new WorkoutRequest(LocalDate.of(2026, 8, 20), note, List.of(), LocalTime.of(18, 0), minutes,
            null, null, null, null, null, null, key, true, List.of(minutes), List.of(10));
    }

    @Test
    void ordinaryWorkoutEditAdvancesCoachTokenBeforeStaleReplacement() {
        var account = new User(); account.setEmail(UUID.randomUUID() + "@example.com"); var user = users.save(account);
        var date = LocalDate.of(2026, 8, 20);
        var original = new WorkoutRequest(date, "First", List.of(), LocalTime.of(18, 0), 12,
            null, null, null, null, null, null, null, true, List.of(12), null);
        var workout = service.create(user, original);
        long staleToken = workout.getRevision();
        var edited = new WorkoutRequest(date, "Edited in app", List.of(), LocalTime.of(18, 0), 15,
            null, null, null, null, null, null, null, true, List.of(15), null);

        service.update(user, workout.getId(), edited);
        service.update(user, workout.getId(), edited);
        var saved = service.requireOwned(user, workout.getId());
        assertEquals(staleToken + 2, saved.getRevision());
        var conflict = assertThrows(ResponseStatusException.class,
            () -> service.updateCoach(user, workout.getId(), staleToken, original));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("Edited in app", service.requireOwned(user, workout.getId()).getNote());
        assertEquals(List.of(15), service.requireOwned(user, workout.getId()).getSaunaRoundsMinutes());
    }

    @Test
    void coachCreateRequiresActualSaunaRoundsAndEnoughElapsedTime() {
        var account = new User(); account.setEmail(UUID.randomUUID() + "@example.com"); var user = users.save(account);
        var date = LocalDate.of(2026, 8, 20);
        var key = UUID.randomUUID().toString();
        var plannedOnly = new WorkoutRequest(date, "No actual rounds", List.of(), null, 12,
            null, null, null, null, null, null, key, true, null, List.of(12));
        var tooShort = new WorkoutRequest(date, "Short duration", List.of(), null, 10,
            null, null, null, null, null, null, key, true, List.of(12), List.of(10));

        assertThrows(BadRequestException.class, () -> service.createCoach(user, plannedOnly));
        assertThrows(BadRequestException.class, () -> service.createCoach(user, tooShort));
        assertEquals(0, jdbc.queryForObject("select count(*) from workouts where user_id = ?", Integer.class, user.getId()));
    }

    @Test
    void coachFullReplacementKeepsRecordedDetailAndSiblingAndRefreshesDateAssessment() {
        var user = assessmentOwner();
        var otherAccount = new User(); otherAccount.setEmail(UUID.randomUUID() + "@example.com"); var other = users.save(otherAccount);
        var date = LocalDate.of(2026, 8, 20);
        var strength = exercises.create(new ExerciseRequest("Coach strength " + UUID.randomUUID(), "Reps", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var cardio = exercises.create(new ExerciseRequest("Coach cardio " + UUID.randomUUID(), "Intervals", ExerciseTrackingMode.CARDIO, ExerciseType.WARM_UP));
        var actualSets = List.of(new WorkoutSegmentRequest(9, null, BigDecimal.valueOf(22.5), null, null, null, null, null, null),
            new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, null, null, true));
        var actualIntervals = List.of(new WorkoutSegmentRequest(null, 93, null, BigDecimal.TEN, BigDecimal.valueOf(0.25), BigDecimal.ZERO, 2, null, null));
        var lines = List.of(new WorkoutLineRequest(strength.getId(), null, null, actualSets, null, null, 42),
            new WorkoutLineRequest(cardio.getId(), 20, 112, actualIntervals, null, null, 93));
        var targets = List.of(new PlannedTargetRequest(strength.getName(), strength.getDescription(), ExerciseTrackingMode.REPS, ExerciseType.TRAINING,
            null, null, List.of(new WorkoutSegmentRequest(10, null, BigDecimal.valueOf(20), null, null, null, null, null, null),
                new WorkoutSegmentRequest(8, null, BigDecimal.valueOf(20), null, null, null, null, null, null))),
            new PlannedTargetRequest(cardio.getName(), cardio.getDescription(), ExerciseTrackingMode.CARDIO, ExerciseType.WARM_UP,
                cardio.getCardioMetric(), null, actualIntervals));
        var end = Instant.parse("2026-08-20T17:19:00Z");
        var original = new WorkoutRequest(date, "Original", lines, LocalTime.of(18, 0), 19,
            1, 4, 0, 2, "Saved plan session", targets, UUID.randomUUID().toString(), end, true, List.of(12), List.of(10));
        var saved = service.createCoach(user, original).workout();
        var sibling = service.create(user, new WorkoutRequest(date, "Sibling", List.of(), null, 8,
            null, null, null, null, null, null, null, true, List.of(8), null));
        service.create(other, new WorkoutRequest(date, "Other user", List.of(), null, 7,
            null, null, null, null, null, null, null, true, List.of(7), null));
        saveDailyRating(user, date);
        var before = service.findCoachEntries(user, date, date);
        assertEquals(List.of(saved.getId(), sibling.getId()), before.stream().map(CoachWorkoutEntry::id).toList());
        assertTrue(service.findCoachEntries(user, date.plusDays(1), date.plusDays(1)).isEmpty());
        assertTrue(before.stream().allMatch(CoachWorkoutEntry::assessmentPresent));
        assertEquals(strength.getId(), before.getFirst().workout().lines().getFirst().exerciseId());
        var revised = new WorkoutRequest(date, "Edited", lines, original.startTime(), original.durationMinutes(),
            original.warmUpMinutes(), original.trainingMinutes(), original.stretchingMinutes(), original.cardioMinutes(),
            original.plannedSessionName(), targets, original.recordingKey(), end, true, original.saunaRoundsMinutes(), original.plannedSaunaRoundsMinutes());
        var changedKey = new WorkoutRequest(date, "Edited", lines, original.startTime(), original.durationMinutes(),
            original.warmUpMinutes(), original.trainingMinutes(), original.stretchingMinutes(), original.cardioMinutes(),
            original.plannedSessionName(), targets, UUID.randomUUID().toString(), end, true, original.saunaRoundsMinutes(), original.plannedSaunaRoundsMinutes());
        assertThrows(BadRequestException.class, () -> service.updateCoach(user, saved.getId(), before.getFirst().updateToken(), changedKey));

        var updated = service.updateCoach(user, saved.getId(), before.getFirst().updateToken(), revised);
        var after = service.findCoachEntries(user, date, date);
        assertEquals(1, updated.getRevision());
        assertEquals("Edited", after.getFirst().workout().note());
        assertTrue(after.getFirst().assessmentPresent());
        assertTrue(after.get(1).assessmentPresent());
        assertEquals("Sibling", after.get(1).workout().note());
        assertEquals(42, after.getFirst().workout().lines().getFirst().exerciseDurationSeconds());
        assertTrue(after.getFirst().workout().lines().getFirst().sets().get(1).skipped());
        assertEquals(CardioMetric.SPEED_KPH, after.getFirst().workout().lines().get(1).cardioMetric());
        assertEquals(93, after.getFirst().workout().lines().get(1).intervals().getFirst().durationSeconds());
        assertEquals(end, after.getFirst().workout().endTime());
        assertEquals(targets.getFirst().segments().size(), after.getFirst().workout().plannedTargets().getFirst().segments().size());
        assertEquals(List.of(12), after.getFirst().workout().saunaRoundsMinutes());
        assertEquals(List.of(10), after.getFirst().workout().plannedSaunaRoundsMinutes());
        assertThrows(com.jllado.weightcontrol.service.NotFoundException.class,
            () -> service.updateCoach(other, saved.getId(), 1, revised));
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection MariaDBContainer<?> database() { return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("workout_timing"); }
    }
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;
    @Autowired WorkoutService service;
    @Autowired ExerciseService exercises;
    @Autowired UserRepository users;
    @Autowired Validator validator;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired HealthDataContextService context;
    @Autowired WeeklyMetricsCalculator metrics;
    @Autowired WorkoutAssessmentService assessments;
    @Autowired com.jllado.weightcontrol.repository.CoachingPlanRepository plans;
    @Autowired com.jllado.weightcontrol.repository.WorkoutAssessmentRepository ratings;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired TrainingBalanceService trainingBalance;

    @Test void guidedWorkoutPersistsExerciseTimeAndExplicitSkipsWhileAllowingOmittedExercises() throws Exception {
        var newUser = new User(); newUser.setEmail(UUID.randomUUID() + "@example.com"); var user = users.save(newUser);
        var first = exercises.create(new ExerciseRequest("Guided first " + UUID.randomUUID(), "Reps", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var omitted = exercises.create(new ExerciseRequest("Guided omitted " + UUID.randomUUID(), "Reps", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var group = UUID.randomUUID().toString();
        var plannedSegments = List.of(new WorkoutSegmentRequest(10, null, BigDecimal.valueOf(20), null, null, null, null, null, null), new WorkoutSegmentRequest(8, null, BigDecimal.valueOf(20), null, null, null, null, null, null));
        var targets = List.of(
            new PlannedTargetRequest(first.getName(), first.getDescription(), ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, plannedSegments, group),
            new PlannedTargetRequest(omitted.getName(), omitted.getDescription(), ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, plannedSegments, group));
        var actual = List.of(
            new WorkoutSegmentRequest(9, null, BigDecimal.valueOf(22.5), null, null, null, null, null, null),
            new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, null, null, true));
        var request = new WorkoutRequest(LocalDate.of(2026, 9, 20), null,
            List.of(new WorkoutLineRequest(first.getId(), null, null, actual, null, group, 42)), null, null, null, null, null, null, "Guided session", targets);
        var saved = service.create(user, request);
        var loaded = service.requireOwned(user, saved.getId());
        assertEquals(42, loaded.getLines().getFirst().getExerciseDurationSeconds());
        assertEquals(2, loaded.getLines().getFirst().getSegments().size());
        assertTrue(loaded.getLines().getFirst().getSegments().get(1).isSkipped());
        assertNull(loaded.getLines().getFirst().getSegments().get(1).getRepetitions());
        assertEquals(2, loaded.getPlannedTargets().size());
        assertEquals(2, loaded.getPlannedTargets().getFirst().segments().size());
        assertEquals(1, trainingBalance.week(user, LocalDate.of(2026, 9, 20)).totalSets());
        var aggregate = metrics.summarizeWorkouts(List.of(loaded));
        assertEquals(1, aggregate.strengthSetCount());
        assertEquals(0, aggregate.durationReadingCount());
        assertEquals(0, aggregate.strengthVolumeKg().compareTo(new BigDecimal("202.50")));
        var response = json.readTree(json.writeValueAsString(WorkoutResponse.from(loaded)));
        assertEquals(42, response.at("/lines/0/exerciseDurationSeconds").asInt());
        assertTrue(response.at("/lines/0/sets/1/skipped").asBoolean());
        assertThrows(BadRequestException.class, () -> service.create(user, new WorkoutRequest(LocalDate.of(2026, 9, 20), null,
            List.of(new WorkoutLineRequest(first.getId(), null, null, actual, null, group, 42)), null, null, null, null, null, null)));

        var omittedWorkout = service.create(user, new WorkoutRequest(LocalDate.of(2026, 9, 21), null, List.of(), null, null, null, null, null, null, "Nothing logged", targets));
        assertTrue(service.requireOwned(user, omittedWorkout.getId()).getLines().isEmpty());
    }

    @Test void persistsCalculatesAndClearsSessionTimingWithoutChangingExerciseDurations() throws Exception {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var exercise = exercises.create(new ExerciseRequest("Timing " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var lines = List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null)), null));
        var date = LocalDate.of(2026, 8, 20);
        var legacy = json.readValue("{\"workoutDate\":\"2026-08-20\",\"lines\":[]}", WorkoutRequest.class);
        assertNull(legacy.startTime()); assertNull(legacy.durationMinutes());
        var saved = service.create(user, new WorkoutRequest(date, null, lines, null, null, null, null, null, null));
        assertNull(service.requireOwned(user, saved.getId()).getDurationMinutes());
        assertNull(jdbc.queryForObject("select start_time from workouts where id = ?", String.class, saved.getId()));

        service.update(user, saved.getId(), new WorkoutRequest(date, null, lines, LocalTime.MIDNIGHT, 1, 10, 45, 0, null));
        var loaded = service.requireOwned(user, saved.getId());
        assertEquals(LocalTime.MIDNIGHT, loaded.getStartTime());
        assertEquals(55, loaded.getDurationMinutes());
        assertEquals(0, loaded.getStretchingMinutes());
        assertEquals(30, loaded.getLines().getFirst().getSegments().getFirst().getDurationSeconds());
        var response = json.readTree(json.writeValueAsString(WorkoutResponse.from(loaded)));
        assertEquals("00:00", response.get("startTime").asText());
        assertEquals(55, response.get("durationMinutes").asInt());
        var comparable = AssessmentWorkoutData.comparable(loaded, Set.of());
        assertTrue(comparable.lines().isEmpty());
        assertEquals(55, comparable.durationMinutes());
        assertEquals(10, comparable.warmUpMinutes());
        assertEquals(45, AssessmentWorkoutData.from(loaded).trainingMinutes());

        service.update(user, saved.getId(), new WorkoutRequest(date, null, lines, null, 40, null, null, null, null));
        loaded = service.requireOwned(user, saved.getId());
        assertNull(loaded.getStartTime()); assertNull(loaded.getWarmUpMinutes()); assertEquals(40, loaded.getDurationMinutes());
        service.update(user, saved.getId(), new WorkoutRequest(date, null, lines, LocalTime.of(18, 30), null, null, null, null, null));
        loaded = service.requireOwned(user, saved.getId());
        assertEquals(LocalTime.of(18, 30), loaded.getStartTime()); assertNull(loaded.getDurationMinutes());
        service.update(user, saved.getId(), new WorkoutRequest(date, null, lines, null, null, null, null, null, null));
        assertNull(service.requireOwned(user, saved.getId()).getStartTime());
    }

    @Test void persistsExactPerformedDurationOutsideFiveSecondSteps() {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var exercise = exercises.create(new ExerciseRequest("Exact duration " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var line = new WorkoutLineRequest(exercise.getId(), null, null, List.of(
            new WorkoutSegmentRequest(null, 65, null, null, null, null, null, null, null),
            new WorkoutSegmentRequest(null, 76, null, null, null, null, null, null, null)), null);

        var saved = service.create(user, new WorkoutRequest(LocalDate.of(2026, 8, 20), null, List.of(line), null, null, null, null, null, null));
        var loaded = service.requireOwned(user, saved.getId());

        assertEquals(List.of(65, 76), loaded.getLines().getFirst().getSegments().stream().map(WorkoutSegment::getDurationSeconds).toList());
        assertEquals(List.of(65, 76), WorkoutResponse.from(loaded).lines().getFirst().sets().stream().map(WorkoutSetResponse::durationSeconds).toList());
    }

    @Test void persistsTheActualWorkoutEndTimestamp() throws Exception {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var exercise = exercises.create(new ExerciseRequest("Completed workout " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var lines = List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null)), null));
        var completion = Instant.parse("2026-08-20T10:42:17.123Z");
        var request = new WorkoutRequest(LocalDate.of(2026, 8, 20), null, lines, LocalTime.of(12, 0), null, null, null, null, null,
            null, null, UUID.randomUUID().toString(), completion, false, null, null);
        var saved = service.create(user, request);
        var loaded = service.requireOwned(user, saved.getId());
        assertEquals(completion, loaded.getEndTime());
        assertEquals(completion, json.readValue(json.writeValueAsString(WorkoutResponse.from(loaded)), WorkoutResponse.class).endTime());
    }

    @Test void separateCardioPersistsAndReachesCoachWithoutChangingExerciseMetrics() throws Exception {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var exercise = exercises.create(new ExerciseRequest("Cardio timing " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var lines = List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null)), null));
        var date = LocalDate.of(2026, 8, 20);
        var request = new WorkoutRequest(date, null, lines, LocalTime.of(8, 0), 999, 2, 10, 0, 5);
        assertTrue(validator.validate(request).isEmpty());
        var saved = service.create(user, request);
        var loaded = service.requireOwned(user, saved.getId());
        assertEquals(17, loaded.getDurationMinutes());
        assertEquals(5, loaded.getCardioMinutes());
        assertEquals(5, WorkoutResponse.from(loaded).cardioMinutes());
        assertEquals(5, AssessmentWorkoutData.from(loaded).cardioMinutes());
        assertEquals(5, AssessmentWorkoutData.comparable(loaded, Set.of(exercise.getId())).cardioMinutes());
        var result = context.getHealthContext(user, date, date, Set.of(CoachDomain.TRAINING), OffsetDateTime.now());
        var training = (com.jllado.weightcontrol.api.dto.CoachDtos.TrainingContext) result.data().get(CoachDomain.TRAINING);
        assertEquals(5, training.days().getFirst().sessions().getFirst().cardioMinutes());
        assertEquals(30, metrics.summarizeWorkouts(service.findAll(user)).totalDurationSeconds());
        assertFalse(json.writeValueAsString(context.getReflectionContext(user, date)).contains("cardioMinutes"));
        assertFalse(validator.validate(new WorkoutRequest(date, null, lines, null, null, 0, 1, 0, -1)).isEmpty());
        final var owner = user;
        assertThrows(BadRequestException.class, () -> service.create(owner, new WorkoutRequest(date, null, lines, null, null, null, null, null, 5)));
        assertThrows(BadRequestException.class, () -> service.create(owner, new WorkoutRequest(date, null, lines, null, null, 1, Integer.MAX_VALUE, 0, 1)));
        assertThrows(com.fasterxml.jackson.databind.JsonMappingException.class, () -> json.readValue("{\"cardioMinutes\":1.5}", WorkoutRequest.class));
    }

    @Test void saunaOnlyRoundsPersistAsActivityMinutesWithoutTrainingLoad() {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var date = LocalDate.of(2026, 8, 20);
        var saved = service.create(user, new WorkoutRequest(date, "Two rounds", List.of(), null, null, null, null, null, null,
            "Planned sauna", List.of(), null, true, List.of(12, 8), List.of(10, 8)));
        var loaded = service.requireOwned(user, saved.getId());
        assertTrue(loaded.isSaunaSession());
        assertEquals(List.of(12, 8), loaded.getSaunaRoundsMinutes());
        assertEquals(List.of(10, 8), loaded.getPlannedSaunaRoundsMinutes());
        assertEquals(20, loaded.getDurationMinutes());
        assertTrue(WorkoutResponse.from(loaded).lines().isEmpty());
        assertEquals(20, AssessmentWorkoutData.from(loaded).durationMinutes());
        assertEquals(List.of(10, 8), AssessmentWorkoutData.from(loaded).plannedSaunaRoundsMinutes());
        assertEquals(0, metrics.summarizeWorkouts(service.findAll(user)).totalDurationSeconds());
        assertEquals(1, metrics.summarizeWorkouts(service.findAll(user)).workoutCount());
        var training = (com.jllado.weightcontrol.api.dto.CoachDtos.TrainingContext) context.getHealthContext(user, date, date, Set.of(CoachDomain.TRAINING), OffsetDateTime.now()).data().get(CoachDomain.TRAINING);
        assertEquals(List.of(12, 8), training.days().getFirst().sessions().getFirst().saunaRoundsMinutes());
        service.update(user, saved.getId(), new WorkoutRequest(date, null, List.of(), null, null, 0, 0, 0, 0,
            "Planned sauna", List.of(), null, true, List.of(15, 8), List.of(10, 8)));
        loaded = service.requireOwned(user, saved.getId());
        assertEquals(23, loaded.getDurationMinutes());
        assertEquals(List.of(10, 8), loaded.getPlannedSaunaRoundsMinutes());
        final var owner = user;
        assertThrows(BadRequestException.class, () -> service.create(owner, new WorkoutRequest(date, null, List.of(), null, null, null, null, null, null,
            null, null, null, true, List.of(), null)));
        assertThrows(BadRequestException.class, () -> service.create(owner, new WorkoutRequest(date, null, List.of(), null, 5, null, null, null, null,
            null, null, null, true, List.of(10), null)));
    }

    @Test void multipleSessionsKeepIndependentIdentityAndAggregateWithoutLosingSameDayEntries() throws Exception {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var other = new User(); other.setEmail(UUID.randomUUID() + "@example.com"); other = users.save(other);
        var exercise = exercises.create(new ExerciseRequest("Session " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var lines = List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null)), null));
        var date = LocalDate.of(2026, 8, 20);
        var late = service.create(user, new WorkoutRequest(date, "Evening", lines, LocalTime.of(18, 0), 30, null, null, null, null));
        var untimed = service.create(user, new WorkoutRequest(date, "Untimed", lines, null, null, null, null, null, null));
        var morning = service.create(user, new WorkoutRequest(date, "Morning", lines, LocalTime.of(8, 0), 45, null, null, null, null));
        var sameTime = service.create(user, new WorkoutRequest(date, "Same time", lines, LocalTime.of(8, 0), 10, null, null, null, null));
        var expected = List.of(morning.getId(), sameTime.getId(), late.getId(), untimed.getId());
        assertEquals(expected, service.findAll(user).stream().map(Workout::getId).toList());
        assertEquals(expected, service.findPreloadWorkouts(user, date).stream().map(Workout::getId).toList());
        assertEquals(List.of(date), service.findDiaryPage(user, 0, 2).getContent());
        assertEquals(expected, service.findOnDates(user, List.of(date)).stream().map(Workout::getId).toList());
        assertTrue(service.findDiaryPage(user, 1, 2).isEmpty());
        assertEquals(4, service.findDashboardWorkouts(user, date).currentWorkouts().size());
        assertEquals(4, service.findDashboardWorkouts(user, date.plusWeeks(1)).previousWeekWorkouts().size());
        assertTrue(service.findAll(other).isEmpty());
        final var owner = other;
        assertThrows(NotFoundException.class, () -> service.requireOwned(owner, morning.getId()));
        var result = context.getHealthContext(user, date, date, Set.of(CoachDomain.TRAINING), OffsetDateTime.now());
        var training = (com.jllado.weightcontrol.api.dto.CoachDtos.TrainingContext) result.data().get(CoachDomain.TRAINING);
        assertEquals(1, training.days().size());
        assertEquals(4, training.days().stream().flatMap(day -> day.sessions().stream()).map(session -> session.sessionReference()).distinct().count());
        var reflection = context.getReflectionContext(user, date);
        assertEquals(4, reflection.workouts().days().size());
        assertFalse(json.writeValueAsString(reflection).contains("sessionReference"));
        assertThrows(NotFoundException.class, () -> assessments.getContext(owner, date, null));
        assertEquals(120, metrics.summarizeWorkouts(service.findAll(user)).totalDurationSeconds());
        assertEquals(4, metrics.summarizeWorkouts(service.findAll(user)).workoutCount());
        String reference = morning.getSessionReference();
        service.update(user, morning.getId(), new WorkoutRequest(date.plusDays(1), "Moved", lines, null, null, null, null, null, null));
        assertEquals(reference, service.requireOwned(user, morning.getId()).getSessionReference());
        service.delete(user, late.getId());
        final var sessionOwner = user;
        assertThrows(BadRequestException.class, () -> assessments.getContext(sessionOwner, date, late.getSessionReference()));
        assertEquals(2, service.findDashboardWorkouts(user, date).currentWorkouts().size());
        assertEquals(10, service.requireOwned(user, sameTime.getId()).getDurationMinutes());
    }

    @Test void appAndCoachPersistIdenticalEvidenceAndRefreshOnlyTheAffectedDays() {
        var user = assessmentOwner();
        var other = assessmentOwner();
        var date = LocalDate.of(2026, 8, 20);
        var workout = assessmentWorkout(date);
        var request = new WorkoutRequest(date, null, workout.lines(), null, 10, null, null, null, null,
            null, null, UUID.randomUUID().toString());
        var first = service.create(user, request);
        var fromCoach = service.createCoach(other, request).workout();
        var saved = ratings.findByUserAndWorkoutDate(user, date).orElseThrow();
        var coachSaved = ratings.findByUserAndWorkoutDate(other, date).orElseThrow();
        assertEquals(saved.getGoalAlignmentScore(), coachSaved.getGoalAlignmentScore());
        assertEquals(saved.getEstimatedTrainingDemandScore(), coachSaved.getEstimatedTrainingDemandScore());
        assertEquals(saved.getRationale(), coachSaved.getRationale());
        assertEquals(saved.getStrength(), coachSaved.getStrength());
        assertEquals(saved.getImprovement(), coachSaved.getImprovement());

        // A legacy manually rated day and an unrated day both acquire the automatic result on edit.
        jdbc.update("update workout_assessments set goal_alignment_score=10, rationale='Manual', automatic=false where id=?", saved.getId());
        jdbc.update("delete from workout_assessments where id=?", coachSaved.getId());
        var tomorrow = new WorkoutRequest(date.plusDays(1), null, request.lines(), null, null, null, null, null, null);
        var future = service.create(user, tomorrow);
        var untouched = ratings.findByUserAndWorkoutDate(user, tomorrow.workoutDate()).orElseThrow();
        assertEquals("Manual", ratings.findByUserAndWorkoutDate(user, date).orElseThrow().getRationale());
        assertTrue(ratings.findByUserAndWorkoutDate(other, date).isEmpty());

        service.update(user, first.getId(), request);
        service.updateCoach(other, fromCoach.getId(), fromCoach.getRevision(), request);
        var edited = ratings.findByUserAndWorkoutDate(user, date).orElseThrow();
        assertTrue(edited.isAutomatic());
        assertEquals(saved.getId(), edited.getId());
        assertEquals(saved.getGoalAlignmentScore(), edited.getGoalAlignmentScore());
        assertEquals(saved.getRationale(), edited.getRationale());
        assertEquals(saved.getImprovement(), edited.getImprovement()); // Tomorrow cannot become comparison evidence.
        assertEquals(edited.getRationale(), ratings.findByUserAndWorkoutDate(other, date).orElseThrow().getRationale());
        assertEquals(untouched.getUpdatedAt(), ratings.findByUserAndWorkoutDate(user, tomorrow.workoutDate()).orElseThrow().getUpdatedAt());

        var second = service.create(user, workout);
        assertTrue(ratings.findByUserAndWorkoutDate(user, date).orElseThrow().getStrength().startsWith("2 completed"));
        service.update(user, first.getId(), tomorrow);
        assertTrue(ratings.findByUserAndWorkoutDate(user, date).orElseThrow().getStrength().startsWith("1 completed"));
        assertTrue(ratings.findByUserAndWorkoutDate(user, tomorrow.workoutDate()).orElseThrow().getStrength().startsWith("2 completed"));
        service.delete(user, second.getId());
        assertTrue(ratings.findByUserAndWorkoutDate(user, date).isEmpty());
        assertThrows(NotFoundException.class, () -> assessments.getContext(user, date, null));
        service.delete(user, future.getId());
        assertTrue(ratings.findByUserAndWorkoutDate(user, tomorrow.workoutDate()).orElseThrow().getStrength().startsWith("1 completed"));
    }

    @Autowired com.jllado.weightcontrol.repository.WorkoutPlanRepository workoutPlans;

    @Test void sameWeekCatchUpReallocatesAcrossDiaryEditsAndRepairsOlderAutomaticRatingsOnce() {
        var owner = assessmentOwner();
        var monday = LocalDate.of(2026, 8, 17);
        var request = assessmentWorkout(monday);
        var exercise = exercises.require(request.lines().getFirst().exerciseId());
        var hold = new WorkoutPlanDay.Target(exercise.getId(), exercise.getName(), exercise.getDescription(),
            exercise.getTrackingMode(), exercise.getExerciseType(), null,
            List.of(new WorkoutPlanDay.Segment(null, 30, null, null, null, null, null, null, null)), null);
        var planned = new WorkoutPlanDay.Session("Monday core", null, List.of(hold));
        var schedule = new WorkoutPlan();
        schedule.setUser(owner);
        schedule.setStartDate(monday.minusWeeks(1));
        schedule.setReviewDate(monday.plusWeeks(1));
        schedule.setUpdateToken(UUID.randomUUID().toString());
        schedule.setCreatedAt(schedule.getStartDate().atStartOfDay(ZoneOffset.UTC).toInstant());
        schedule.setUpdatedAt(schedule.getCreatedAt());
        schedule.setDays(Arrays.stream(DayOfWeek.values()).map(day -> new WorkoutPlanDay(day, day != DayOfWeek.MONDAY,
            day == DayOfWeek.MONDAY ? List.of(planned) : List.of())).toList());
        workoutPlans.saveAndFlush(schedule);
        java.util.function.Function<LocalDate, WorkoutRequest> record = date -> new WorkoutRequest(date, null,
            request.lines(), null, 10, null, null, null, null);
        var friday = monday.plusDays(4);
        service.create(owner, record.apply(friday));
        var original = ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow();
        assertEquals(10, original.getGoalAlignmentScore());
        var period = assessments.getContext(owner, friday, null).planningWeek();
        assertEquals(friday.minusDays(6), period.startDate());
        assertEquals(friday, period.endDate());
        assertEquals(List.of(new WorkoutWeekAllocation.CreditedSession(monday, friday, 1, "Monday core", 100)), period.creditedSessions());
        var stale = dailyRatingRequest(owner, friday);
        var thursday = service.create(owner, record.apply(friday.minusDays(1)));
        assertEquals(10, ratings.findByUserAndWorkoutDate(owner, friday.minusDays(1)).orElseThrow().getGoalAlignmentScore());
        assertNotEquals(10, ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow().getGoalAlignmentScore());
        assertTrue(assessments.getContext(owner, friday, null).planningWeek().creditedSessions().isEmpty());
        assertThrows(BadRequestException.class, () -> assessments.save(owner, friday, null, stale));
        service.update(owner, thursday.getId(), record.apply(friday.plusDays(1)));
        assertEquals(10, assessments.getContext(owner, friday, null).currentAssessment().goalAlignmentScore());
        service.delete(owner, thursday.getId());

        jdbc.update("update workout_assessments set weekly_alignment=false, alignment_version=1, generated_goal=false, goal_snapshot='Dated weekly rest day', goal_alignment_score=5, rationale='Old date-only rule' where id=?", original.getId());
        assessments.upgradeWeeklyAlignment(owner.getId());
        var repaired = ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow();
        assertEquals(10, repaired.getGoalAlignmentScore());
        assertEquals(original.getEstimatedTrainingDemandScore(), repaired.getEstimatedTrainingDemandScore());
        assertEquals(original.getGoalSnapshot(), repaired.getGoalSnapshot());
        assertEquals(original.getStrength(), repaired.getStrength());
        assertEquals(original.getImprovement(), repaired.getImprovement());
        assessments.upgradeWeeklyAlignment(owner.getId());
        assertEquals(repaired.getUpdatedAt(), ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow().getUpdatedAt());
        // The user can also type a goal identical to a built-in label.
        jdbc.update("update coaching_plans set goal='Dated weekly rest day', created_at='2026-08-01 00:00:00', updated_at='2026-08-01 00:00:00' where user_id=?", owner.getId());
        jdbc.update("update workout_assessments set weekly_alignment=false, alignment_version=1, generated_goal=false, goal_snapshot='Dated weekly rest day' where id=?", original.getId());
        assessments.upgradeWeeklyAlignment(owner.getId());
        assertEquals("Dated weekly rest day", ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow().getGoalSnapshot());
        jdbc.update("update workout_assessments set automatic=false, weekly_alignment=false, alignment_version=1, goal_alignment_score=4, rationale='My rating' where id=?", original.getId());
        assessments.upgradeWeeklyAlignment(owner.getId());
        assertEquals("My rating", ratings.findByUserAndWorkoutDate(owner, friday).orElseThrow().getRationale());
    }

    @Autowired WorkoutAlignmentUpgrade alignmentUpgrade;
    @Autowired WeeklySummaryService weeklySummaries;

    @Test void startupRefreshesPreviouslyAlignedAutomaticRatingsOnceWithoutRewritingOtherEvidence() {
        var owner = assessmentOwner();
        owner.setAccessRole(AccessRole.OWNER);
        owner = users.save(owner);
        var date = LocalDate.of(2026, 8, 20);
        var unassessedDate = date.plusDays(1);
        service.create(owner, assessmentWorkout(date));
        service.create(owner, assessmentWorkout(unassessedDate));
        var expected = ratings.findByUserAndWorkoutDate(owner, date).orElseThrow();
        assertEquals(WorkoutAssessmentService.ALIGNMENT_VERSION, expected.getAlignmentVersion());
        jdbc.update("delete from workout_assessments where user_id=?", owner.getId());
        jdbc.update("""
            insert into workout_assessments (user_id, workout_date, automatic, weekly_alignment, goal_alignment_score,
                estimated_training_demand_score, rationale, strength, improvement, next_workout_action, goal_snapshot)
            values (?, ?, true, true, 1, 9, 'Old explanation', 'Saved workload', 'Saved comparison', 'Old action', 'My dated goal')
            """, owner.getId(), date);
        for (AccessRole role : java.util.Arrays.asList(AccessRole.TESTER, null)) {
            var other = new User();
            other.setEmail(UUID.randomUUID() + "@example.com");
            other.setAccessRole(role);
            other = users.save(other);
            jdbc.update("""
                insert into workout_assessments (user_id, workout_date, automatic, weekly_alignment, goal_alignment_score,
                    estimated_training_demand_score, rationale, strength, improvement, next_workout_action, goal_snapshot)
                values (?, ?, true, true, 1, 9, 'Old explanation', 'Workload', 'Comparison', 'Action', 'Dated goal')
                """, other.getId(), date);
            assertFalse(ratings.findOwnersNeedingAlignment(WorkoutAssessmentService.ALIGNMENT_VERSION).contains(other.getId()));
        }
        jdbc.update("""
            insert into dashboard_reflections (user_id, reflection_date, window_start, window_end, generated_at, model,
                title, summary, positive_signals_json, watchouts_json, next_actions_json)
            values (?, ?, ?, ?, current_timestamp, 'Coach', 'Training', 'The recorded alignment was 1/10.', '[]', '[]', '[]')
            """, owner.getId(), date, date.minusDays(6), date);
        var reflection = jdbc.queryForMap("select * from dashboard_reflections where user_id=?", owner.getId());
        var report = weeklySummaries.createForFriday(owner, unassessedDate, unassessedDate.plusDays(1));

        alignmentUpgrade.run(null);
        var updated = ratings.findByUserAndWorkoutDate(owner, date).orElseThrow();
        assertEquals(expected.getGoalAlignmentScore(), updated.getGoalAlignmentScore());
        assertEquals(expected.getRationale(), updated.getRationale());
        assertEquals(expected.getNextWorkoutAction(), updated.getNextWorkoutAction());
        assertEquals(9, updated.getEstimatedTrainingDemandScore());
        assertEquals("Saved workload", updated.getStrength());
        assertEquals("Saved comparison", updated.getImprovement());
        assertEquals("My dated goal", updated.getGoalSnapshot());
        assertFalse(ratings.findOwnersNeedingAlignment(WorkoutAssessmentService.ALIGNMENT_VERSION).contains(owner.getId()));
        assertTrue(ratings.findByUserAndWorkoutDate(owner, unassessedDate).isEmpty());
        assertEquals(reflection, jdbc.queryForMap("select * from dashboard_reflections where user_id=?", owner.getId()));
        assertEquals(report.getSnapshotJson(), jdbc.queryForObject("select snapshot_json from weekly_summaries where id=?", String.class, report.getId()));

        alignmentUpgrade.run(null);
        assertEquals(updated.getUpdatedAt(), ratings.findByUserAndWorkoutDate(owner, date).orElseThrow().getUpdatedAt());
    }

    @Test void historyFiltersLoadingBasisAndOwnerBeforeTakingThreePriorDays() {
        var owner = assessmentOwner();
        var other = assessmentOwner();
        var date = LocalDate.of(2026, 8, 20);
        var exercise = exercises.create(new ExerciseRequest("Load comparison " + UUID.randomUUID(), "Reps",
            ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        java.util.function.BiFunction<LocalDate, BigDecimal, WorkoutRequest> day = (when, kg) -> {
            var set = new WorkoutSegmentRequest(8, null, kg, null, null, null, null, null, null);
            var line = new WorkoutLineRequest(exercise.getId(), null, null, List.of(set, set, set), null);
            return new WorkoutRequest(when, null, List.of(line), null, null, null, null, null, null);
        };
        service.create(owner, day.apply(date.minusDays(90), BigDecimal.TEN));
        service.create(owner, day.apply(date.minusDays(91), BigDecimal.valueOf(60)));
        for (int ago = 1; ago <= 3; ago++) service.create(owner, day.apply(date.minusDays(ago), null));
        service.create(other, day.apply(date.minusDays(1), BigDecimal.valueOf(80)));
        service.create(owner, day.apply(date.plusDays(1), BigDecimal.valueOf(80)));
        service.create(owner, day.apply(date, BigDecimal.valueOf(12.5)));
        var assessment = ratings.findByUserAndWorkoutDate(owner, date).orElseThrow();
        assertEquals(4, assessment.getEstimatedTrainingDemandScore()); // Three sets, 125% of the eligible day.
        assertEquals("125% of comparable workload across 1 prior day(s).", assessment.getImprovement());
    }

    @Test void concurrentMutationRejectsWaitingStaleRatingAndWaitingMutationRetainsCalculatedRating() throws Exception {
        final var user = assessmentOwner();
        var date = LocalDate.of(2026, 8, 20);
        var request = assessmentWorkout(date);
        var workout = service.create(user, request);
        var stale = dailyRatingRequest(user, date);
        var transaction = new org.springframework.transaction.support.TransactionTemplate(transactions);
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var pending = transaction.execute(status -> {
                users.findByIdForUpdate(user.getId()).orElseThrow();
                var started = new java.util.concurrent.CountDownLatch(1);
                var save = executor.submit(() -> { started.countDown(); return assessments.save(user, date, null, stale); });
                try {
                    assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    assertThrows(java.util.concurrent.TimeoutException.class, () -> save.get(200, java.util.concurrent.TimeUnit.MILLISECONDS));
                } catch (InterruptedException error) { throw new RuntimeException(error); }
                service.create(user, request);
                return save;
            });
            var rejected = assertThrows(java.util.concurrent.ExecutionException.class, () -> pending.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertInstanceOf(BadRequestException.class, rejected.getCause());
            assertTrue(ratings.findByUserAndWorkoutDate(user, date).isPresent());
            var current = dailyRatingRequest(user, date);
            var pendingEdit = transaction.execute(status -> {
                assessments.save(user, date, null, current);
                var started = new java.util.concurrent.CountDownLatch(1);
                var edit = executor.submit(() -> { started.countDown(); return service.update(user, workout.getId(), request); });
                try {
                    assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    assertThrows(java.util.concurrent.TimeoutException.class, () -> edit.get(200, java.util.concurrent.TimeUnit.MILLISECONDS));
                } catch (InterruptedException error) { throw new RuntimeException(error); }
                return edit;
            });
            pendingEdit.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(ratings.findByUserAndWorkoutDate(user, date).isPresent());
        }
    }

    @Test void latestSaunaFiltersBeforeLimitingAndKeepsItsRecordedBreathsBeyondGenericPreloadHistory() {
        var owner=assessmentOwner();var other=assessmentOwner();LocalDate through=LocalDate.of(2026,8,20);LocalDate sourceDate=through.minusDays(70);
        var lines=new ArrayList<WorkoutLineRequest>();
        for(int index=0;index<6;index++) {
            var stretch=exercises.create(new ExerciseRequest("Sauna stretch "+UUID.randomUUID(),"Recorded breathing hold",ExerciseTrackingMode.SECONDS,ExerciseType.STRETCHING));
            lines.add(new WorkoutLineRequest(stretch.getId(),null,null,List.of(new WorkoutSegmentRequest(null,null,null,null,null,null,null,null,2)),StretchingUnit.BREATHS));
        }
        var request=new WorkoutRequest(sourceDate,"Original sauna",lines,null,null,0,0,0,0,null,null,UUID.randomUUID().toString(),true,List.of(15),null);
        var source=service.create(owner,request);
        var before=json.valueToTree(WorkoutResponse.from(service.requireOwned(owner,source.getId())));
        var ordinary=exercises.create(new ExerciseRequest("Non-sauna "+UUID.randomUUID(),"Hold",ExerciseTrackingMode.SECONDS,ExerciseType.TRAINING,PrimaryMuscleGroup.CORE));
        var ordinaryLines=List.of(new WorkoutLineRequest(ordinary.getId(),null,null,List.of(new WorkoutSegmentRequest(null,30,null,null,null,null,null,null,null)),null));
        for(int day=1;day<=45;day++) service.create(owner,new WorkoutRequest(sourceDate.plusDays(day),null,ordinaryLines,null,null,null,null,null,null));
        service.create(other,new WorkoutRequest(through,null,List.of(),null,12,null,null,null,null,null,null,null,true,List.of(12),null));
        service.create(owner,new WorkoutRequest(through.plusDays(1),null,List.of(),null,8,null,null,null,null,null,null,null,true,List.of(8),null));
        assertEquals(40,service.findPreloadWorkouts(owner,through).size());
        assertFalse(service.findPreloadWorkouts(owner,through).stream().anyMatch(workout -> workout.getId().equals(source.getId())));
        var statistics=entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            var selected=service.findLatestSauna(owner,through).orElseThrow();
            assertEquals(source.getId(),selected.getId());assertEquals(1,statistics.getEntityStatistics(Workout.class.getName()).getLoadCount());
            var response=WorkoutResponse.from(selected);assertEquals(before,json.valueToTree(response));
            assertEquals(6,response.lines().size());assertEquals(List.of(15),response.saunaRoundsMinutes());assertEquals(15,response.durationMinutes());
            assertTrue(response.lines().stream().allMatch(line -> line.stretchingUnit()==StretchingUnit.BREATHS && line.sets().getFirst().breaths()==2));
            assertTrue(service.findLatestSauna(owner,sourceDate.minusDays(1)).isEmpty());
            assertTrue(service.findLatestSauna(other,through.minusDays(1)).isEmpty());
        } finally { statistics.setStatisticsEnabled(false); }
    }

    @Test void latestSaunaUsesWorkoutDateThenNewestCreationThenHighestIdAndPreservesRecordedDetail() {
        var owner=assessmentOwner();LocalDate date=LocalDate.of(2026,8,20);
        var hold=exercises.create(new ExerciseRequest("Exact sauna hold "+UUID.randomUUID(),"93 seconds",ExerciseTrackingMode.SECONDS,ExerciseType.STRETCHING));
        var strength=exercises.create(new ExerciseRequest("Exact sauna strength "+UUID.randomUUID(),"Recorded load",ExerciseTrackingMode.REPS,ExerciseType.TRAINING,PrimaryMuscleGroup.CORE));
        var cardio=exercises.create(new ExerciseRequest("Exact sauna cardio "+UUID.randomUUID(),"Recorded interval",ExerciseTrackingMode.CARDIO,ExerciseType.TRAINING));
        var lines=List.of(
            new WorkoutLineRequest(hold.getId(),null,null,List.of(new WorkoutSegmentRequest(null,93,null,null,null,null,null,null,null)),StretchingUnit.SECONDS,null,93),
            new WorkoutLineRequest(strength.getId(),null,null,List.of(new WorkoutSegmentRequest(7,null,new BigDecimal("12.35"),null,null,null,null,null,null)),null),
            new WorkoutLineRequest(cardio.getId(),29,123,List.of(new WorkoutSegmentRequest(null,93,null,new BigDecimal("7.45"),new BigDecimal("0.23"),new BigDecimal("1.25"),null,null,null)),null));
        var a=service.create(owner,new WorkoutRequest(date,"Newest creation",lines,LocalTime.of(5,0),null,1,2,3,4,"Old plan",null,null,true,List.of(12,8),List.of(10,10)));
        var b=service.create(owner,new WorkoutRequest(date,"Higher id but older creation",List.of(),LocalTime.of(23,0),10,null,null,null,null,null,null,null,true,List.of(10),null));
        var earlier=service.create(owner,new WorkoutRequest(date.minusDays(1),"Older workout date",List.of(),null,10,null,null,null,null,null,null,null,true,List.of(10),null));
        jdbc.update("update workouts set created_at='2026-08-20 15:00:00',updated_at=updated_at where id=?",a.getId());
        jdbc.update("update workouts set created_at='2026-08-20 14:00:00',updated_at=updated_at where id=?",b.getId());
        jdbc.update("update workouts set created_at='2026-08-21 23:00:00',updated_at=updated_at where id=?",earlier.getId());
        assertEquals(a.getId(),service.findLatestSauna(owner,date).orElseThrow().getId());
        var response=WorkoutResponse.from(service.findLatestSauna(owner,date).orElseThrow());
        assertEquals(List.of(12,8),response.saunaRoundsMinutes());assertEquals(30,response.durationMinutes());
        assertEquals(List.of(1,2,3,4),List.of(response.warmUpMinutes(),response.trainingMinutes(),response.stretchingMinutes(),response.cardioMinutes()));
        assertEquals(93,response.lines().get(0).sets().getFirst().durationSeconds());
        assertEquals(new BigDecimal("12.35"),response.lines().get(1).sets().getFirst().weight());
        assertEquals(new BigDecimal("7.45"),response.lines().get(2).intervals().getFirst().speedKph());
        assertEquals(new BigDecimal("0.23"),response.lines().get(2).intervals().getFirst().distanceKm());
        assertEquals(new BigDecimal("1.25"),response.lines().get(2).intervals().getFirst().inclinePercent());
        var c=service.create(owner,new WorkoutRequest(date,"Same creation higher id",List.of(),LocalTime.of(1,0),10,null,null,null,null,null,null,null,true,List.of(10),null));
        jdbc.update("update workouts set created_at='2026-08-20 15:00:00',updated_at=updated_at where id=?",c.getId());
        assertEquals(c.getId(),service.findLatestSauna(owner,date).orElseThrow().getId());
        var empty=assessmentOwner();assertTrue(service.findLatestSauna(empty,date).isEmpty());
    }

    @Test void completedOnlySaunaCopyNeedsNoGuidedProvenanceAndLeavesSkippedSourceUnchanged() {
        var owner = assessmentOwner();
        var date = LocalDate.of(2026, 8, 20);
        var breathing = exercises.create(new ExerciseRequest("Guided sauna breaths " + UUID.randomUUID(), "Breaths", ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING));
        var cardio = exercises.create(new ExerciseRequest("Guided sauna cardio " + UUID.randomUUID(), "Intervals", ExerciseTrackingMode.CARDIO, ExerciseType.TRAINING));
        var strength = exercises.create(new ExerciseRequest("Guided sauna strength " + UUID.randomUUID(), "Load", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var omitted = exercises.create(new ExerciseRequest("Skipped sauna hold " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING));
        var unevenGroup = UUID.randomUUID().toString();
        var singletonGroup = UUID.randomUUID().toString();
        var skipped = new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, null, null, true);
        var breaths = new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, 2);
        var firstInterval = new WorkoutSegmentRequest(null, 93, null, new BigDecimal("7.45"), new BigDecimal("0.23"), new BigDecimal("1.25"), null, null, null);
        var secondInterval = new WorkoutSegmentRequest(null, 47, null, new BigDecimal("6.35"), new BigDecimal("0.11"), new BigDecimal("2.50"), null, null, null);
        var reps = new WorkoutSegmentRequest(7, null, new BigDecimal("12.35"), null, null, null, null, null, null);
        var hold = new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null);
        var targets = List.of(
            new PlannedTargetRequest(breathing.getName(), "Breaths", ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING, null, StretchingUnit.BREATHS, List.of(breaths, breaths), unevenGroup),
            new PlannedTargetRequest(cardio.getName(), "Intervals", ExerciseTrackingMode.CARDIO, ExerciseType.TRAINING, CardioMetric.SPEED_KPH, null, List.of(firstInterval, secondInterval), unevenGroup),
            new PlannedTargetRequest(strength.getName(), "Load", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(reps, reps), singletonGroup),
            new PlannedTargetRequest("Omitted guided partner", "Load", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(reps, reps), singletonGroup),
            new PlannedTargetRequest(omitted.getName(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING, null, StretchingUnit.SECONDS, List.of(hold, hold)));
        var sourceLines = List.of(
            new WorkoutLineRequest(breathing.getId(), null, null, List.of(breaths, skipped), StretchingUnit.BREATHS, unevenGroup, 42),
            new WorkoutLineRequest(cardio.getId(), 29, 123, List.of(firstInterval, secondInterval), null, unevenGroup, 140),
            new WorkoutLineRequest(strength.getId(), null, null, List.of(reps, skipped), null, singletonGroup, 55),
            new WorkoutLineRequest(omitted.getId(), null, null, List.of(skipped, skipped), StretchingUnit.SECONDS, null, 0));
        String sourceKey = UUID.randomUUID().toString();
        var source = service.create(owner, new WorkoutRequest(date, "Original guided note", sourceLines, LocalTime.of(18, 0), null,
            1, 2, 3, 4, "Original guided sauna", targets, sourceKey, true, List.of(12, 8), List.of(10, 10)));
        var before = json.valueToTree(WorkoutResponse.from(service.findLatestSauna(owner, date).orElseThrow()));
        var copyLines = List.of(
            new WorkoutLineRequest(breathing.getId(), null, null, List.of(breaths), StretchingUnit.BREATHS, null, 42),
            new WorkoutLineRequest(cardio.getId(), 29, 123, List.of(firstInterval, secondInterval), null, null, 140),
            new WorkoutLineRequest(strength.getId(), null, null, List.of(reps), null, null, 55));
        String copyKey = UUID.randomUUID().toString();
        var copy = service.create(owner, new WorkoutRequest(date.plusDays(1), null, copyLines, null, 30,
            1, 2, 3, 4, null, null, copyKey, true, List.of(12, 8), null));
        var response = WorkoutResponse.from(service.requireOwned(owner, copy.getId()));
        assertNotEquals(source.getId(), response.id());
        assertNotEquals(source.getSessionReference(), response.sessionReference());
        assertEquals(copyKey, copy.getRecordingKey());
        assertNotEquals(sourceKey, copy.getRecordingKey());
        assertNull(response.note()); assertNull(response.startTime()); assertNull(response.endTime());
        assertNull(response.plannedSessionName()); assertNull(response.plannedTargets()); assertNull(response.plannedSaunaRoundsMinutes());
        assertEquals(List.of(12, 8), response.saunaRoundsMinutes()); assertEquals(30, response.durationMinutes());
        assertEquals(List.of(1, 2, 3, 4), List.of(response.warmUpMinutes(), response.trainingMinutes(), response.stretchingMinutes(), response.cardioMinutes()));
        assertEquals(List.of(breathing.getId(), cardio.getId(), strength.getId()), response.lines().stream().map(WorkoutLineResponse::exerciseId).toList());
        assertTrue(response.lines().stream().allMatch(line -> line.supersetGroupId() == null));
        assertEquals(StretchingUnit.BREATHS, response.lines().get(0).stretchingUnit());
        assertEquals(42, response.lines().get(0).exerciseDurationSeconds()); assertEquals(2, response.lines().get(0).sets().getFirst().breaths());
        assertEquals(2, response.lines().get(1).intervals().size()); assertEquals(29, response.lines().get(1).calories()); assertEquals(123, response.lines().get(1).averageHeartRate());
        assertEquals(93, response.lines().get(1).intervals().get(0).durationSeconds()); assertEquals(new BigDecimal("7.45"), response.lines().get(1).intervals().get(0).speedKph());
        assertEquals(new BigDecimal("0.23"), response.lines().get(1).intervals().get(0).distanceKm()); assertEquals(new BigDecimal("1.25"), response.lines().get(1).intervals().get(0).inclinePercent());
        assertEquals(47, response.lines().get(1).intervals().get(1).durationSeconds()); assertEquals(new BigDecimal("6.35"), response.lines().get(1).intervals().get(1).speedKph());
        assertEquals(new BigDecimal("0.11"), response.lines().get(1).intervals().get(1).distanceKm()); assertEquals(new BigDecimal("2.50"), response.lines().get(1).intervals().get(1).inclinePercent());
        assertEquals(1, response.lines().get(2).sets().size()); assertEquals(7, response.lines().get(2).sets().getFirst().repetitions());
        assertEquals(new BigDecimal("12.35"), response.lines().get(2).sets().getFirst().weight());
        assertTrue(response.lines().stream().flatMap(line -> line.sets().stream()).noneMatch(WorkoutSetResponse::skipped));
        assertEquals(before, json.valueToTree(WorkoutResponse.from(service.requireOwned(owner, source.getId()))));
    }

    private User assessmentOwner() {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var plan = new CoachingPlan(); plan.setUser(user); plan.setGoal("Consistent training"); plan.setStartDate(LocalDate.of(2026, 8, 1));
        plan.setPrinciples(List.of("Consistency")); plan.setPriorities(List.of("Strength")); plan.setActions(List.of("Train regularly")); plans.saveAndFlush(plan);
        return user;
    }

    private WorkoutRequest assessmentWorkout(LocalDate date) {
        var exercise = exercises.create(new ExerciseRequest("Daily " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        return new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null)), null)), null, 10, null, null, null, null);
    }

    private com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.SaveWorkoutAssessmentRequest dailyRatingRequest(User user, LocalDate date) {
        var context = assessments.getContext(user, date, null);
        return new com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.SaveWorkoutAssessmentRequest(8, 7, "Consistent training.", "Good technique.", "Add variety.", "Repeat tomorrow.", context.planUpdatedAt(), context.workoutContextToken(), true);
    }

    private void saveDailyRating(User user, LocalDate date) { assessments.save(user, date, null, dailyRatingRequest(user, date)); }

    @Test void diaryAndPreloadHydrateOnlySelectedSessions() {
        var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); user = users.save(user);
        var other = new User(); other.setEmail(UUID.randomUUID() + "@example.com"); other = users.save(other);
        var exercise = exercises.create(new ExerciseRequest("Pagination " + UUID.randomUUID(), "Hold", ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var segment = new WorkoutSegmentRequest(null, 30, BigDecimal.ZERO, null, null, null, null, null, null);
        var lines = List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(segment, segment), null));
        var date = LocalDate.of(2026, 8, 20);
        var ids = new ArrayList<Long>();
        for (int i = 0; i < 45; i++) {
            ids.add(service.create(user, new WorkoutRequest(date.minusDays(i / 3), null, lines, LocalTime.of(8 + i % 3, 0), null, null, null, null, null)).getId());
        }
        service.create(other, new WorkoutRequest(date.plusDays(1), null, lines, null, null, null, null, null, null));
        var statistics = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            var page = service.findDiaryPage(user, 1, 10);
            assertEquals(15, page.getTotalElements());
            assertEquals(0, statistics.getEntityStatistics(Workout.class.getName()).getLoadCount());
            var sessions = service.findOnDates(user, page.getContent());
            assertEquals(ids.subList(30, 45), sessions.stream().map(Workout::getId).toList());
            assertEquals(15, statistics.getEntityStatistics(Workout.class.getName()).getLoadCount());
            assertTrue(sessions.stream().allMatch(workout -> WorkoutResponse.from(workout).lines().getFirst().sets().size() == 2));
            statistics.clear();
            var preloads = service.findPreloadWorkouts(user, date.minusDays(1));
            assertEquals(ids.subList(3, 43), preloads.stream().map(Workout::getId).toList());
            assertEquals(40, statistics.getEntityStatistics(Workout.class.getName()).getLoadCount());
            assertEquals(2, WorkoutResponse.from(preloads.getLast()).lines().getFirst().sets().size());
            statistics.clear();
            var empty = service.findDiaryPage(user, 5, 10);
            assertTrue(empty.isEmpty());
            assertEquals(15, empty.getTotalElements());
            assertTrue(service.findPreloadWorkouts(user, date.minusDays(20)).isEmpty());
            assertEquals(0, statistics.getEntityStatistics(Workout.class.getName()).getLoadCount());
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test void validatesTimingAtTheRequestAndServiceBoundaries() throws Exception {
        var owner = new User(); owner.setEmail(UUID.randomUUID() + "@example.com"); final var user = users.save(owner);
        var date = LocalDate.of(2026, 8, 20);
        for (var invalid : List.of(
            new WorkoutRequest(date, null, List.of(), null, 0, null, null, null, null),
            new WorkoutRequest(date, null, List.of(), null, null, -1, 2, 3, null))) {
            assertTrue(validator.validate(invalid).stream().anyMatch(v -> v.getPropertyPath().toString().endsWith("Minutes")));
        }
        for (var invalid : List.of(
            new WorkoutRequest(date, null, List.of(), null, null, 5, null, 2, null),
            new WorkoutRequest(date, null, List.of(), null, null, 0, 0, 0, null),
            new WorkoutRequest(date, null, List.of(), null, null, Integer.MAX_VALUE, 1, 0, null))) {
            assertThrows(BadRequestException.class, () -> service.create(user, invalid));
        }
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class, () -> json.readValue("{\"startTime\":\"25:00\"}", WorkoutRequest.class));
        for (String field : List.of("durationMinutes", "warmUpMinutes", "trainingMinutes", "stretchingMinutes")) {
            assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class, () -> json.readValue("{\"" + field + "\":1.5}", WorkoutRequest.class));
        }
        var request = json.readValue("{\"startTime\":\"18:30\"}", WorkoutRequest.class);
        assertEquals(LocalTime.of(18, 30), request.startTime());
    }
}
