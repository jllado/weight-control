package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.CoachDtos;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.UserRepository;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example", "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-30-bytes-long"})
class WorkoutPlanPersistenceTest {
    @Test
    void reviewReminderUsesCurrentOwnerAndClearsAfterPostponementOrReplacement() {
        var owner = user();
        var request = week(List.of());
        var plan = service.create(owner, request);
        var date = request.reviewDate();
        assertTrue(workoutPlans.findDueReviewDate(owner, date.minusDays(1)).isEmpty());
        assertEquals(date, workoutPlans.findDueReviewDate(owner, date).orElseThrow());
        assertEquals(date, workoutPlans.findDueReviewDate(owner, date.plusDays(1)).orElseThrow());
        assertTrue(workoutPlans.findDueReviewDate(user(), date).isEmpty());
        var postponed = new WorkoutPlanRequest(request.startDate(), date.plusWeeks(1), request.notes(), request.days());
        var updated = service.update(owner, plan.id(), new WorkoutPlanUpdateRequest(postponed, plan.updateToken()));
        assertEquals(plan.days(), updated.days());
        assertTrue(workoutPlans.findDueReviewDate(owner, date).isEmpty());
        service.create(owner, new WorkoutPlanRequest(request.startDate(), date.plusWeeks(2), request.notes(), request.days()));
        assertTrue(workoutPlans.findDueReviewDate(owner, date.plusWeeks(1)).isEmpty());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection MariaDBContainer<?> database() { return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("workout_plans"); }
    }
    @Autowired WorkoutPlanService service;
    @Autowired ExerciseService exercises;
    @Autowired UserRepository users;
    @Autowired Validator validator;
    @Autowired JdbcTemplate jdbc;
    @Autowired HealthDataContextService context;
    @Autowired WorkoutService workouts;
    @Autowired ObjectMapper json;
    @Autowired WorkoutAssessmentService assessments;
    @Autowired com.jllado.weightcontrol.repository.CoachingPlanRepository coachingPlans;
    @Autowired com.jllado.weightcontrol.repository.WorkoutPlanRepository workoutPlans;

    @Autowired WorkoutPlanProgressService progress;
    @Autowired CoachingPlanService coaching;

    @Test void confirmsDatedStrengthEvidenceAndFreezesItWhenThePlanEnds() {
        var owner = user();
        var other = user();
        var strength = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var offPlan = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var base = week(List.of(new WorkoutPlanLineRequest(strength.getId(), List.of(reps(8)), null)));
        var start = LocalDate.of(2021, 10, 4); // Monday, inside the owner's Saturday planning week.
        var finish = start.plusDays(26);
        var plan = service.create(owner, new WorkoutPlanRequest(start, start.plusWeeks(1), null, base.days()));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?",
            "2021-10-01 10:00:00", "2021-10-01 10:00:00", plan.id());
        var goal = new com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanRequest(
            "Synthetic strength goal", List.of(), List.of(), List.of(), start, null, null);
        coaching.replace(owner, goal);
        var proposal = progress.current(owner).orElseThrow();
        assertFalse(proposal.confirmed());
        assertEquals(4, proposal.targetWeeks());
        assertNull(proposal.plannedFinishDate());
        assertTrue(proposal.weeks().isEmpty());
        var confirmation = new WorkoutMilestoneRequest(goal.goal(), start, start, finish, 2, true);
        assertThrows(NotFoundException.class, () -> progress.save(other, plan.id(), confirmation));
        assertThrows(BadRequestException.class, () -> progress.save(owner, plan.id(),
            new WorkoutMilestoneRequest(goal.goal(), start, start, finish, 2, false)));
        assertThrows(BadRequestException.class, () -> progress.save(owner, plan.id(),
            new WorkoutMilestoneRequest(goal.goal(), start, start, start.minusDays(1), 2, true)));
        assertThrows(ResponseStatusException.class, () -> progress.save(owner, plan.id(),
            new WorkoutMilestoneRequest("Different goal", start, start, finish, 2, true)));

        // Two dates plus a same-day repeat cannot turn an adjacent pair into a qualifying week.
        for (int offset : List.of(0, 0, 1, 5, 6, 7, 12, 14)) logProgressWorkout(owner, start.plusDays(offset), strength);
        logProgressWorkout(owner, start.plusDays(20), offPlan);
        // The same band exercise logged as an independent work break has no saved plan prescription.
        workouts.create(owner, new WorkoutRequest(start.plusDays(21), null,
            List.of(new WorkoutLineRequest(strength.getId(), null, null, List.of(reps(8)), null)), null, null, null, null, null, null));
        // A planned session earns no strength credit when only an extra exercise was performed.
        var skipped = new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, null, null, true);
        workouts.create(owner, new WorkoutRequest(start.plusDays(22), null,
            List.of(new WorkoutLineRequest(strength.getId(), null, null, List.of(skipped), null),
                new WorkoutLineRequest(offPlan.getId(), null, null, List.of(reps(8)), null)),
            null, null, null, null, null, null, null, List.of(progressTarget(strength))));
        logProgressWorkout(other, start.plusDays(3), strength);
        var saved = progress.save(owner, plan.id(), confirmation);
        assertEquals(saved, progress.get(owner, plan.id()));
        assertEquals(new WorkoutPlanSessionProgress(2, 2, false), saved.sessionProgress());
        assertEquals(27L, saved.totalDays().longValue());
        assertEquals(27, saved.elapsedDays());
        assertEquals(2, saved.qualifyingWeeks());
        assertEquals(2, saved.bestStreak());
        assertEquals(0, saved.currentStreak());
        assertEquals(start.plusDays(14), saved.achievedDate());
        assertEquals(5, saved.weeks().size());
        var first = saved.weeks().getFirst();
        assertTrue(first.partial());
        assertEquals(List.of(start, start.plusDays(1)), first.trainingDates());
        assertFalse(first.qualifies());
        assertEquals(start.plusDays(7), saved.weeks().get(1).qualifyingDate());
        assertEquals(List.of(start.plusDays(20), start.plusDays(21), start.plusDays(22)), saved.weeks().get(3).workoutDates());
        assertTrue(saved.weeks().get(3).trainingDates().isEmpty());
        assertTrue(saved.weeks().getLast().workoutDates().isEmpty());

        coaching.replace(owner, new com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanRequest(
            "Changed goal", List.of(), List.of(), List.of(), start.plusDays(10), null, null));
        var pending = progress.current(owner).orElseThrow();
        assertFalse(pending.confirmed());
        assertEquals("Changed goal", pending.goal());
        var replacement = service.create(owner, base);
        var archived = progress.get(owner, plan.id());
        assertNotNull(archived.actualFinishDate());
        assertEquals(saved.goal(), archived.goal());
        assertEquals(saved.weeks(), archived.weeks());
        assertEquals(saved.sessionProgress(), archived.sessionProgress());
        logProgressWorkout(owner, start.plusDays(3), strength);
        assertEquals(archived, progress.get(owner, plan.id()));
        assertThrows(NotFoundException.class, () -> progress.get(other, plan.id()));
        assertThrows(ResponseStatusException.class, () -> progress.save(owner, plan.id(), confirmation));
        assertFalse(progress.current(owner).orElseThrow().confirmed());
        service.archiveCurrent(owner, replacement.id(), replacement.updateToken());
        var unconfirmed = progress.get(owner, replacement.id());
        assertEquals("Changed goal", unconfirmed.goal());
        assertEquals(start.plusDays(10), unconfirmed.goalStartDate());
        assertFalse(unconfirmed.confirmed());
        assertEquals(4, unconfirmed.targetWeeks());
        assertNull(unconfirmed.plannedFinishDate());
        assertTrue(unconfirmed.weeks().isEmpty());

        var nextPlan = service.create(owner, base);
        coaching.replace(owner, new com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanRequest(
            "Future goal", List.of(), List.of(), List.of(), LocalDate.now(com.jllado.weightcontrol.util.DateTimes.USER_ZONE).plusWeeks(1), null, null));
        service.archiveCurrent(owner, nextPlan.id(), nextPlan.updateToken());
        var future = progress.get(owner, nextPlan.id());
        assertNull(future.goal());
        assertNull(future.goalStartDate());
        assertFalse(future.confirmed());
        assertEquals(unconfirmed, progress.get(owner, replacement.id()));
    }

    @Test void countsCreditedWalksThroughReviewAcrossTheSaturdayBoundaryAndFreezesThem() throws Exception {
        var owner = user();
        var monday = LocalDate.of(2020, 12, 7);
        var indoor = walkingExerciseId("indoor-walking");
        var outdoor = walkingExerciseId("outdoor-walking");
        var days = Arrays.stream(DayOfWeek.values()).map(day -> {
            var exerciseId = switch (day) {
                case MONDAY, WEDNESDAY -> indoor;
                case SATURDAY -> outdoor;
                default -> null;
            };
            var sessions = exerciseId == null ? List.<WorkoutPlanSessionRequest>of() : List.of(
                new WorkoutPlanSessionRequest("Easy walk", null, List.of(new WorkoutPlanLineRequest(exerciseId, List.of(duration(300)), null))));
            return new WorkoutPlanDayRequest(day, sessions.isEmpty(), null, null, sessions);
        }).toList();
        var plan = service.create(owner, new WorkoutPlanRequest(monday, monday.plusDays(6), null, days));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?",
            "2020-12-06 10:00:00", "2020-12-06 10:00:00", plan.id());
        logCardio(owner, monday.minusDays(1), indoor, 300);
        logCardio(owner, monday.plusDays(7), outdoor, 300);
        assertWalkProgress(owner, 0);
        var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var walk = exercises.require(indoor);
        var target = new PlannedTargetRequest(walk.getName(), walk.getDescription(), walk.getTrackingMode(), walk.getExerciseType(),
            walk.getCardioMetric(), StretchingUnit.SECONDS, List.of(duration(300)));
        workouts.create(owner, new WorkoutRequest(monday, null, List.of(
            new WorkoutLineRequest(indoor, null, null, List.of(duration(120)), null),
            new WorkoutLineRequest(stretch.getId(), null, null, List.of(duration(30)), null)), null, null, null, null, null, null, "Easy walk", List.of(target)));
        assertWalkProgress(owner, 1);
        logCardio(owner, monday.plusDays(2), indoor, 180);
        logCardio(owner, monday.plusDays(3), indoor, 300);
        logCardio(owner, monday.plusDays(4), outdoor, 300); // Cannot fulfill Saturday from the preceding planning week.
        assertWalkProgress(owner, 2);
        var saturday = logCardio(owner, monday.plusDays(5), outdoor, 300);
        assertWalkProgress(owner, 3);
        service.archiveCurrent(owner, plan.id(), plan.updateToken());
        workouts.delete(owner, saturday.getId());
        assertEquals(new WorkoutPlanSessionProgress(3, 3, true), progress.get(owner, plan.id()).sessionProgress());
        jdbc.update("update workout_plans set archived_progress_json = json_remove(archived_progress_json, '$.sessionProgress') where id = ?", plan.id());
        var legacy = progress.get(owner, plan.id());
        assertEquals(monday, legacy.planStartDate());
        assertNull(legacy.sessionProgress());
    }

    @Test void scheduleEditsPreserveEarlierSlotsAndTheirSessionTypeThroughTheReviewDay() {
        var owner = user();
        var monday = LocalDate.of(2020, 12, 7);
        var review = monday.plusDays(2);
        var strength = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var original = week(List.of(new WorkoutPlanLineRequest(strength.getId(), List.of(reps(8)), null)));
        var plan = service.create(owner, new WorkoutPlanRequest(monday, review, null, original.days()));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?",
            "2020-12-06 10:00:00", "2020-12-06 10:00:00", plan.id());
        logProgressWorkout(owner, monday, strength);

        var walking = walkingExerciseId("walking");
        var revised = new ArrayList<>(week(List.of()).days());
        revised.set(2, new WorkoutPlanDayRequest(DayOfWeek.WEDNESDAY, false, null,
            List.of(new WorkoutPlanLineRequest(walking, List.of(duration(300)), null))));
        service.update(owner, plan.id(), new WorkoutPlanUpdateRequest(new WorkoutPlanRequest(monday, review, null, revised), plan.updateToken()));
        jdbc.update("update workout_plans set updated_at = ? where id = ?", "2020-12-08 10:00:00", plan.id());
        logCardio(owner, review, walking, 120);
        assertEquals(new WorkoutPlanSessionProgress(2, 2, false), progress.current(owner).orElseThrow().sessionProgress());
    }

    private Long walkingExerciseId(String key) {
        return jdbc.queryForObject("select id from exercises where built_in_image_key = ?", Long.class, key);
    }

    private WorkoutSegmentRequest duration(int seconds) {
        return new WorkoutSegmentRequest(null, seconds, null, null, null, null, null, null, null);
    }

    private Workout logCardio(User owner, LocalDate date, Long exerciseId, int seconds) {
        return workouts.create(owner, new WorkoutRequest(date, null,
            List.of(new WorkoutLineRequest(exerciseId, null, null, List.of(duration(seconds)), null)), null, null, null, null, null, null));
    }

    private void assertWalkProgress(User owner, int logged) {
        assertEquals(new WorkoutPlanSessionProgress(logged, 3, true), progress.current(owner).orElseThrow().sessionProgress());
    }

    @Test void archivesAnUntimedStrengthLogSavedOnTheMadridFinishDate() {
        var owner = user();
        var strength = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var base = week(List.of(new WorkoutPlanLineRequest(strength.getId(), List.of(reps(8)), null)));
        var today = LocalDate.now(com.jllado.weightcontrol.util.DateTimes.USER_ZONE);
        var start = today.minusWeeks(1);
        var plan = service.create(owner, new WorkoutPlanRequest(start, today, null, base.days()));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?",
            start.minusDays(1).atStartOfDay(), start.minusDays(1).atStartOfDay(), plan.id());
        var futureGoalStart = today.plusDays(2);
        coaching.replace(owner, new com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanRequest(
            "Upcoming strength goal", List.of(), List.of(), List.of(), futureGoalStart, null, null));
        var request = new WorkoutMilestoneRequest("Upcoming strength goal", futureGoalStart, start, today.plusWeeks(3), 2, true);
        logProgressWorkout(owner, start, strength);
        var beforeGoal = progress.save(owner, plan.id(), request);
        assertEquals(8, beforeGoal.elapsedDays());
        assertEquals(29L, beforeGoal.totalDays().longValue());
        assertEquals(futureGoalStart, beforeGoal.trackingStartDate());
        assertTrue(beforeGoal.weeks().isEmpty());
        var revisedStart = start.plusDays(2);
        var revisedGoal = "Revised strength goal";
        coaching.replace(owner, new com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanRequest(
            revisedGoal, List.of(), List.of(), List.of(), revisedStart, null, null));
        progress.save(owner, plan.id(), new WorkoutMilestoneRequest(revisedGoal, revisedStart, start, today.plusWeeks(2), 3, true));
        logProgressWorkout(owner, today, strength);

        service.archiveCurrent(owner, plan.id(), plan.updateToken());
        var archived = progress.get(owner, plan.id());
        assertEquals(revisedGoal, archived.goal());
        assertEquals(revisedStart, archived.trackingStartDate());
        assertEquals(revisedStart, archived.weeks().getFirst().fromDate());
        assertEquals(8, archived.elapsedDays());
        assertEquals(22L, archived.totalDays().longValue());
        assertEquals(3, archived.targetWeeks());
        assertEquals(today, archived.actualFinishDate());
        assertEquals(today, archived.throughDate());
        assertEquals(List.of(today), archived.weeks().getLast().trainingDates());
    }

    private void logProgressWorkout(User owner, LocalDate date, Exercise exercise) {
        workouts.create(owner, new WorkoutRequest(date, null,
            List.of(new WorkoutLineRequest(exercise.getId(), null, null, List.of(reps(8)), null)), null, null, null, null, null, null,
            null, List.of(progressTarget(exercise))));
    }

    private PlannedTargetRequest progressTarget(Exercise exercise) {
        return new PlannedTargetRequest(exercise.getName(), exercise.getDescription(), exercise.getTrackingMode(),
            exercise.getExerciseType(), exercise.getCardioMetric(), StretchingUnit.SECONDS, List.of(reps(8)));
    }

    @Test void preservesPerSessionRestAndZeroThroughAppAndCoachReplacement() throws Exception {
        var owner = user();
        var training = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var base = week(List.of());
        var sessions = List.of(
            new WorkoutPlanSessionRequest("Early", null, List.of(restLine(training, 0), restLine(stretch, 20))),
            new WorkoutPlanSessionRequest("Late", null, List.of(restLine(training, 45), restLine(stretch, 0))),
            new WorkoutPlanSessionRequest("Default", null, List.of(restLine(training, null), restLine(stretch, null))));
        var days = new ArrayList<>(base.days());
        days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, sessions));
        var request = new WorkoutPlanRequest(base.startDate(), base.reviewDate(), base.notes(), days);
        var created = service.create(owner, request);

        assertPlanRest(json.valueToTree(service.get(owner, created.id())).path("days"));
        assertPlanRest(json.readTree(jdbc.queryForObject("select days_json from workout_plans where id = ?", String.class, created.id())));
        var updated = service.update(owner, created.id(), new WorkoutPlanUpdateRequest(request, created.updateToken()));
        service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, updated.updateToken(), true, 1));
        assertPlanRest(json.valueToTree(service.editContext(owner)).path("plan").path("days"));
        var coach = context.getHealthContext(owner, base.startDate(), base.startDate(), Set.of(CoachDomain.WORKOUT_PLAN), OffsetDateTime.now());
        assertPlanRest(json.valueToTree(((CoachDtos.WorkoutPlanContext) coach.data().get(CoachDomain.WORKOUT_PLAN)).plan()).path("days"));
        assertThrows(NotFoundException.class, () -> service.get(user(), created.id()));
        service.create(owner, week(List.of()));
        assertNotNull(service.get(owner, created.id()).archivedAt());
        assertPlanRest(json.valueToTree(service.get(owner, created.id())).path("days"));
    }

    @Test void readsLegacyMissingAndExplicitNullRestWithoutTurningEitherIntoZero() throws Exception {
        var owner = user();
        var training = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var created = service.create(owner, week(List.of(restLine(training, null))));
        var persistedDays = json.readTree(jdbc.queryForObject("select days_json from workout_plans where id = ?", String.class, created.id()));
        var target = (com.fasterxml.jackson.databind.node.ObjectNode) persistedDays.get(0).path("sessions").get(0).path("lines").get(0);
        target.remove("restSeconds");
        jdbc.update("update workout_plans set days_json = ? where id = ?", json.writeValueAsString(persistedDays), created.id());
        var legacy = json.valueToTree(service.get(owner, created.id())).path("days").get(0).path("sessions").get(0).path("lines").get(0);
        assertTrue(legacy.path("restSeconds").isNull());
        target.putNull("restSeconds");
        jdbc.update("update workout_plans set days_json = ? where id = ?", json.writeValueAsString(persistedDays), created.id());
        assertTrue(json.valueToTree(service.get(owner, created.id())).path("days").get(0).path("sessions").get(0).path("lines").get(0).path("restSeconds").isNull());
    }

    private WorkoutPlanLineRequest restLine(Exercise exercise, Integer restSeconds) throws Exception {
        var segment = exercise.getExerciseType() == ExerciseType.STRETCHING
            ? new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null) : reps(8);
        var line = (com.fasterxml.jackson.databind.node.ObjectNode) json.valueToTree(new WorkoutPlanLineRequest(exercise.getId(), List.of(segment), null));
        line.put("restSeconds", restSeconds);
        return json.readerFor(WorkoutPlanLineRequest.class).without(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(line);
    }

    private void assertPlanRest(com.fasterxml.jackson.databind.JsonNode days) {
        var sessions = days.get(0).path("sessions");
        assertEquals(json.getNodeFactory().numberNode(0), sessions.get(0).path("lines").get(0).path("restSeconds"));
        assertEquals(json.getNodeFactory().numberNode(20), sessions.get(0).path("lines").get(1).path("restSeconds"));
        assertEquals(json.getNodeFactory().numberNode(45), sessions.get(1).path("lines").get(0).path("restSeconds"));
        assertEquals(json.getNodeFactory().numberNode(0), sessions.get(1).path("lines").get(1).path("restSeconds"));
        assertTrue(sessions.get(2).path("lines").get(0).path("restSeconds").isNull());
        assertTrue(sessions.get(2).path("lines").get(1).path("restSeconds").isNull());
    }

    @Test void preservesSupersetMembershipInPlansAndCoachContext() throws Exception {
        var owner = user();
        var first = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var second = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var groupId = UUID.randomUUID().toString();
        var plan = service.create(owner, week(List.of(
            new WorkoutPlanLineRequest(first.getId(), List.of(reps(8), reps(8)), null, groupId),
            new WorkoutPlanLineRequest(second.getId(), List.of(new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null), new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null)), StretchingUnit.SECONDS, groupId)
        )));

        var lines = service.get(owner, plan.id()).days().getFirst().sessions().getFirst().lines();
        assertEquals(List.of(groupId, groupId), lines.stream().map(WorkoutPlanDay.Target::supersetGroupId).toList());
        var coachPlan = CoachDtos.PlannedWeek.from(plan).days().getFirst().lines();
        assertEquals(List.of(groupId, groupId), coachPlan.stream().map(CoachDtos.PlannedExercise::supersetGroupId).toList());
        assertThrows(BadRequestException.class, () -> service.create(owner, week(List.of(
            new WorkoutPlanLineRequest(first.getId(), List.of(reps(8), reps(8)), null, groupId),
            new WorkoutPlanLineRequest(second.getId(), List.of(new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null)), StretchingUnit.SECONDS, groupId)
        ))));
    }

    @Test void preservesBreathsInCoachReplacementArchivesAndLegacySnapshots() throws Exception {
        var owner = user(); var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var hold = new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, 6);
        var request = week(List.of(new WorkoutPlanLineRequest(stretch.getId(), List.of(hold), StretchingUnit.BREATHS)));
        var plan = service.create(owner, request);
        var edited = service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, plan.updateToken(), true, 1));
        assertEquals(6, service.get(owner, plan.id()).days().getFirst().lines().getFirst().segments().getFirst().breaths());
        var coach = CoachDtos.PlannedWeek.from(edited).days().getFirst().lines().getFirst();
        assertEquals(StretchingUnit.BREATHS, coach.stretchingUnit());
        assertEquals(6, coach.segments().getFirst().breaths());
        service.create(owner, week(List.of()));
        assertEquals(edited.days(), service.get(owner, plan.id()).days());
        var legacy = json.readValue("{\"exerciseId\":1,\"exerciseName\":\"Stretch\",\"exerciseDescription\":\"Hold\",\"trackingMode\":\"SECONDS\",\"exerciseType\":\"STRETCHING\",\"segments\":[{\"durationSeconds\":30}]}", WorkoutPlanDay.Target.class);
        assertEquals(StretchingUnit.SECONDS, legacy.stretchingUnit());
        assertEquals(30, legacy.segments().getFirst().durationSeconds());
        assertNull(legacy.segments().getFirst().breaths());
    }

    @Test void persistsSnapshotsAndArchivesOnlyOnNewCommitment() {
        var owner = user(); var other = user();
        var exercise = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var request = week(List.of(new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(8)), null)));
        var first = service.create(owner, request);
        assertEquals(request.startDate(), service.current(owner).orElseThrow().startDate());
        assertEquals(7, first.days().size());
        assertTrue(service.current(other).isEmpty());
        assertTrue(service.archive(other, 0, 10).items().isEmpty());
        assertThrows(NotFoundException.class, () -> service.get(other, first.id()));
        assertThrows(NotFoundException.class, () -> service.update(other, first.id(), new WorkoutPlanUpdateRequest(request, first.updateToken())));
        String originalName = first.days().getFirst().lines().getFirst().exerciseName();
        exercises.update(exercise.getId(), new ExerciseRequest("Renamed " + UUID.randomUUID(), "New description", ExerciseTrackingMode.SECONDS, ExerciseType.WARM_UP));
        var edited = service.update(owner, first.id(), new WorkoutPlanUpdateRequest(request, first.updateToken()));
        assertEquals(originalName, edited.days().getFirst().lines().getFirst().exerciseName());
        assertEquals(ExerciseTrackingMode.REPS, edited.days().getFirst().lines().getFirst().trackingMode());
        assertTrue(service.archive(owner, 0, 10).items().isEmpty());
        assertThrows(ResponseStatusException.class, () -> service.update(owner, first.id(), new WorkoutPlanUpdateRequest(request, first.updateToken())));
        exercises.delete(exercise.getId());
        var next = service.create(owner, request);
        var archived = service.get(owner, first.id());
        assertNotNull(archived.archivedAt());
        assertEquals(edited.days().getFirst().sessions().getFirst().lines().getFirst().segments().getFirst().repetitions(), archived.days().getFirst().sessions().getFirst().lines().getFirst().segments().getFirst().repetitions());
        assertEquals(next.id(), service.current(owner).orElseThrow().id());
        assertEquals(first.id(), service.archive(owner, 0, 1).items().getFirst().id());
        assertThrows(BadRequestException.class, () -> service.update(owner, first.id(), new WorkoutPlanUpdateRequest(request, edited.updateToken())));
        assertThrows(ResponseStatusException.class, () -> service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, edited.updateToken(), true, 1)));
        var changed = week(List.of(new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(10)), null)));
        var saved = service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(changed, next.updateToken(), true, 1));
        assertEquals(10, saved.days().getFirst().lines().getFirst().segments().getFirst().repetitions());
        assertEquals(next.days().subList(1, 7), saved.days().subList(1, 7));
        var reloaded = service.get(owner, saved.id());
        assertEquals(saved.days().size(), reloaded.days().size());
        assertEquals(10, reloaded.days().getFirst().sessions().getFirst().lines().getFirst().segments().getFirst().repetitions());
        assertEquals("Recovery", reloaded.days().get(1).note());
        assertEquals(0, jdbc.queryForObject("select count(*) from workouts where user_id = ?", Integer.class, owner.getId()));
    }

    @Test void validatesTargetsAndRollsBackFailedReplacement() {
        var owner = user();
        var training = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var timed = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING);
        var cardio = exercise(ExerciseTrackingMode.CARDIO, ExerciseType.WARM_UP);
        var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var lines = List.of(
            new WorkoutPlanLineRequest(training.getId(), List.of(reps(8), reps(10)), null),
            new WorkoutPlanLineRequest(timed.getId(), List.of(new WorkoutSegmentRequest(null, 65, BigDecimal.ONE, null, null, null, null, null, null)), null),
            new WorkoutPlanLineRequest(cardio.getId(), List.of(new WorkoutSegmentRequest(null, 600, null, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO, 2, null, null)), null),
            new WorkoutPlanLineRequest(stretch.getId(), List.of(new WorkoutSegmentRequest(null, 35, null, null, null, null, null, null, null)), null));
        var valid = week(lines);
        assertTrue(validator.validate(valid).isEmpty());
        var plan = service.create(owner, valid);
        for (var invalid : List.of(
            week(List.of(new WorkoutPlanLineRequest(training.getId(), List.of(reps(0)), null))),
            week(List.of(lines.getFirst(), lines.getFirst())),
            week(List.of(new WorkoutPlanLineRequest(stretch.getId(), List.of(new WorkoutSegmentRequest(null, 32, null, null, null, null, null, null, null)), null))),
            week(List.of(new WorkoutPlanLineRequest(timed.getId(), List.of(new WorkoutSegmentRequest(null, 76, BigDecimal.ONE, null, null, null, null, null, null)), null))),
            week(List.of(new WorkoutPlanLineRequest(cardio.getId(), List.of(reps(10)), null))),
            new WorkoutPlanRequest(valid.startDate(), valid.startDate().minusDays(1), null, valid.days()),
            new WorkoutPlanRequest(valid.startDate(), valid.reviewDate(), null, Collections.nCopies(7, valid.days().getFirst())))) {
            assertThrows(BadRequestException.class, () -> service.create(owner, invalid));
            assertEquals(plan.id(), service.current(owner).orElseThrow().id());
            assertTrue(service.archive(owner, 0, 10).items().isEmpty());
        }
        var invalidDurationReplacement = week(List.of(new WorkoutPlanLineRequest(timed.getId(), List.of(new WorkoutSegmentRequest(null, 76, BigDecimal.ONE, null, null, null, null, null, null)), null)));
        assertThrows(BadRequestException.class, () -> service.update(owner, plan.id(), new WorkoutPlanUpdateRequest(invalidDurationReplacement, plan.updateToken())));
        assertEquals(plan.id(), service.current(owner).orElseThrow().id());
        assertEquals(plan.updateToken(), service.current(owner).orElseThrow().updateToken());
        assertTrue(service.archive(owner, 0, 10).items().isEmpty());
        assertFalse(validator.validate(week(List.of(new WorkoutPlanLineRequest(training.getId(), List.of(), null)))).isEmpty());
        assertFalse(validator.validate(new WorkoutPlanRequest(null, null, null, List.of())).isEmpty());
        for (Boolean confirmation : Arrays.asList(false, null)) {
            var request = new CoachWorkoutPlanUpdateRequest(valid, plan.updateToken(), confirmation, 1);
            assertFalse(validator.validate(request).isEmpty());
            assertThrows(BadRequestException.class, () -> service.updateConfirmed(owner, request));
        }
        assertEquals(plan.updateToken(), service.current(owner).orElseThrow().updateToken());
        assertThrows(BadRequestException.class, () -> service.archive(owner, -1, 10));
    }

    @Test void identifiesWeekdayAndExerciseWhenPlanTargetsAreInvalid() {
        var owner = user();
        var treadmill = exercises.create(new ExerciseRequest("Treadmill " + UUID.randomUUID(), "Intervals", ExerciseTrackingMode.CARDIO, ExerciseType.WARM_UP));
        var cadenceTarget = new WorkoutPlanLineRequest(treadmill.getId(), List.of(
            new WorkoutSegmentRequest(null, 600, null, null, null, null, null, null, null, BigDecimal.ONE)
        ), null);

        var error = assertThrows(BadRequestException.class, () -> service.create(owner, week(List.of(cadenceTarget))));

        assertEquals("MONDAY — " + treadmill.getName() + ": Only elliptical intervals use cadence in RPM", error.getMessage());
    }

    @Test void storesIndependentSessionsReadsLegacyDaysAndSnapshotsRecordingTargets() {
        var owner = user();
        var exercise = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var target = new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(8)), null);
        var request = week(List.of());
        var days = new ArrayList<>(request.days());
        days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, List.of(
            new WorkoutPlanSessionRequest(null, "Early", List.of(target)),
            new WorkoutPlanSessionRequest("Evening", "Second round", List.of(target))
        )));
        var plan = service.create(owner, new WorkoutPlanRequest(request.startDate(), request.reviewDate(), request.notes(), days));
        var originalExerciseName = plan.days().getFirst().sessions().getFirst().lines().getFirst().exerciseName();
        assertEquals(2, plan.days().getFirst().sessions().size());
        assertNull(plan.days().getFirst().sessions().getFirst().name());
        assertEquals("Evening", plan.days().getFirst().sessions().get(1).name());
        assertFalse(json.valueToTree(plan).path("days").get(0).has("lines"));

        exercises.update(exercise.getId(), new ExerciseRequest("Renamed after plan", "Changed", ExerciseTrackingMode.SECONDS, ExerciseType.WARM_UP));
        var edited = service.update(owner, plan.id(), new WorkoutPlanUpdateRequest(new WorkoutPlanRequest(request.startDate(), request.reviewDate(), request.notes(), days), plan.updateToken()));
        assertEquals(originalExerciseName, edited.days().getFirst().sessions().get(1).lines().getFirst().exerciseName());
        assertEquals(8, edited.days().getFirst().sessions().getFirst().lines().getFirst().segments().getFirst().repetitions());

        var legacy = new WorkoutPlanDaysJsonConverter().convertToEntityAttribute("[{\"day\":\"MONDAY\",\"rest\":false,\"note\":\"Old note\",\"lines\":[{\"exerciseId\":1,\"exerciseName\":\"Old exercise\",\"exerciseDescription\":\"Old description\",\"trackingMode\":\"REPS\",\"exerciseType\":\"TRAINING\",\"segments\":[{\"repetitions\":8}]}]}]");
        assertEquals(1, legacy.getFirst().sessions().size());
        assertNull(legacy.getFirst().sessions().getFirst().name());
        assertEquals("Old note", legacy.getFirst().sessions().getFirst().note());

        var recordedExercise = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var recordTarget = new PlannedTargetRequest("Planned press", "Snapshot detail", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, StretchingUnit.SECONDS,
            List.of(new WorkoutSegmentRequest(8, null, BigDecimal.valueOf(20), null, null, null, null, null, null)));
        var workout = workouts.create(owner, new WorkoutRequest(LocalDate.now().minusDays(1), null,
            List.of(new WorkoutLineRequest(recordedExercise.getId(), null, null, List.of(reps(10)), null)), null, null, null, null, null, null,
            "Upper body", List.of(recordTarget)));
        exercises.update(exercise.getId(), new ExerciseRequest("Current plan exercise", "Current instructions", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, List.of(
            new WorkoutPlanSessionRequest("Renamed session", "Edited later", List.of(new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(12)), null)))
        )));
        var revisedPlan = service.update(owner, plan.id(), new WorkoutPlanUpdateRequest(
            new WorkoutPlanRequest(request.startDate(), request.reviewDate(), request.notes(), days), edited.updateToken()));
        assertEquals("Renamed session", revisedPlan.days().getFirst().sessions().getFirst().name());
        assertEquals(12, revisedPlan.days().getFirst().sessions().getFirst().lines().getFirst().segments().getFirst().repetitions());
        exercises.update(recordedExercise.getId(), new ExerciseRequest("Current press", "Current catalog", ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var reloaded = workouts.requireOwned(owner, workout.getId());
        assertEquals("Upper body", reloaded.getPlannedSessionName());
        assertEquals("Planned press", reloaded.getPlannedTargets().getFirst().exerciseName());
        assertEquals(8, reloaded.getPlannedTargets().getFirst().segments().getFirst().repetitions());
        assertEquals(10, reloaded.getLines().getFirst().getSegments().getFirst().getRepetitions());
    }

    @Test void coachCanCreateFirstPlanAfterConfirmationAndLegacyRestNotesSurviveCanonicalRead() {
        var owner = user();
        var request = week(List.of());
        assertThrows(BadRequestException.class, () -> service.updateConfirmed(user(), new CoachWorkoutPlanUpdateRequest(request, "unexpected-token", true, 1)));
        var created = service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, null, true, 1));
        assertEquals(created.id(), service.current(owner).orElseThrow().id());
        assertThrows(ResponseStatusException.class, () -> service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, "unexpected-token", true, 1)));
        assertThrows(BadRequestException.class, () -> service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, null, false, 1)));

        var legacy = new WorkoutPlanDaysJsonConverter().convertToEntityAttribute("[{\"day\":\"MONDAY\",\"rest\":true,\"note\":\"Recovery\",\"lines\":[]}]");
        assertTrue(legacy.getFirst().sessions().isEmpty());
        assertEquals("Recovery", legacy.getFirst().note());
    }

    @Test void archivesWithoutReplacementAndRestoresAnIndependentCompleteWeek() {
        var owner = user();
        var press = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var request = week(List.of());
        var days = new ArrayList<>(request.days());
        var pressTarget = new WorkoutPlanLineRequest(press.getId(), List.of(reps(8), reps(6)), null, "a1", 45);
        var breath = new WorkoutSegmentRequest(null, null, null, null, null, null, null, null, 3);
        var stretchTarget = new WorkoutPlanLineRequest(stretch.getId(), List.of(breath, breath), StretchingUnit.BREATHS, "a1", 0);
        days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, List.of(
            new WorkoutPlanSessionRequest("Early", "First session", List.of(pressTarget, stretchTarget)),
            new WorkoutPlanSessionRequest("Evening", "Sauna", List.of(), true, List.of(6, 8)))));
        var plan = service.create(owner, new WorkoutPlanRequest(request.startDate(), request.reviewDate(), request.notes(), days));
        var target = new PlannedTargetRequest(press.getName(), press.getDescription(), ExerciseTrackingMode.REPS, ExerciseType.TRAINING,
            null, StretchingUnit.SECONDS, List.of(reps(8)));
        var logged = workouts.create(owner, new WorkoutRequest(LocalDate.now().minusDays(1), "Logged result",
            List.of(new WorkoutLineRequest(press.getId(), null, null, List.of(reps(7)), null)), null, null, null, null, null, null,
            "Early", List.of(target)));
        exercises.update(press.getId(), new ExerciseRequest("Renamed " + UUID.randomUUID(), "New catalog instructions",
            ExerciseTrackingMode.REPS, ExerciseType.TRAINING, PrimaryMuscleGroup.CORE));
        var loggedBefore = WorkoutResponse.from(workouts.requireOwned(owner, logged.getId()));
        var other = user();
        var start = LocalDate.now().plusDays(1);
        var dates = new WorkoutPlanRestoreRequest(start, start.plusWeeks(4), null);
        assertThrows(BadRequestException.class, () -> service.restore(owner, plan.id(), dates));
        assertThrows(NotFoundException.class, () -> service.archiveCurrent(other, plan.id(), plan.updateToken()));
        assertThrows(ResponseStatusException.class, () -> service.archiveCurrent(owner, plan.id(), "old-token"));
        var originalDays = service.current(owner).orElseThrow().days();
        service.archiveCurrent(owner, plan.id(), plan.updateToken());
        var archived = service.get(owner, plan.id());
        assertNotNull(archived.archivedAt());
        assertTrue(service.current(owner).isEmpty());
        assertEquals(originalDays, archived.days());
        assertEquals(List.of(plan.id()), service.archive(owner, 0, 10).items().stream().map(WorkoutPlanSummary::id).toList());
        assertThrows(NotFoundException.class, () -> service.restore(other, plan.id(), dates));
        assertThrows(BadRequestException.class, () -> service.restore(owner, plan.id(), new WorkoutPlanRestoreRequest(start, start.minusDays(1), null)));

        var copy = service.restore(owner, plan.id(), dates);
        assertNotEquals(plan.id(), copy.id());
        assertNotEquals(plan.updateToken(), copy.updateToken());
        assertNull(copy.archivedAt());
        assertEquals(start, copy.startDate());
        assertEquals(start.plusWeeks(4), copy.reviewDate());
        assertEquals(archived.notes(), copy.notes());
        assertEquals(archived.days(), service.current(owner).orElseThrow().days());
        assertThrows(ResponseStatusException.class, () -> service.restore(owner, plan.id(), dates));

        service.update(owner, copy.id(), new WorkoutPlanUpdateRequest(request, copy.updateToken()));
        assertThrows(ResponseStatusException.class, () -> service.restore(owner, plan.id(),
            new WorkoutPlanRestoreRequest(start, start.plusWeeks(4), copy.updateToken())));
        var edited = service.current(owner).orElseThrow();
        var replacement = service.restore(owner, plan.id(), new WorkoutPlanRestoreRequest(start, start.plusWeeks(4), edited.updateToken()));
        assertNotEquals(edited.id(), replacement.id());
        assertEquals(archived.days(), replacement.days());
        assertEquals(edited.days(), service.get(owner, edited.id()).days());
        assertNotNull(service.get(owner, edited.id()).archivedAt());
        assertEquals(archived, service.get(owner, archived.id()));
        assertEquals(loggedBefore, WorkoutResponse.from(workouts.requireOwned(owner, logged.getId())));
    }

    @Test void unavailableArchivedExercisesPreventActivationAndKeepTheCurrentPlan() {
        var owner = user();
        var exercise = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var source = service.create(owner, week(List.of(new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(8)), null))));
        var current = service.create(owner, week(List.of()));
        var archived = service.get(owner, source.id());
        exercises.delete(exercise.getId());
        var failure = assertThrows(BadRequestException.class, () -> service.restore(owner, archived.id(),
            new WorkoutPlanRestoreRequest(current.startDate(), current.reviewDate(), current.updateToken())));
        assertTrue(failure.getMessage().contains(exercise.getName()));
        assertEquals(current.id(), service.current(owner).orElseThrow().id());
        assertEquals(archived, service.get(owner, archived.id()));
    }

    @Test void concurrentNewPlansLeaveOneCurrentAndOneArchive() throws Exception {
        var owner = user(); var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Callable<WorkoutPlanResponse> create = () -> { ready.countDown(); assertTrue(start.await(10, TimeUnit.SECONDS)); return service.create(owner, week(List.of())); };
            var first = pool.submit(create); var second = pool.submit(create);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            var a = first.get(20, TimeUnit.SECONDS); var b = second.get(20, TimeUnit.SECONDS);
            assertNotEquals(a.id(), b.id());
            assertEquals(1, service.archive(owner, 0, 10).totalElements());
            assertEquals(1, jdbc.queryForObject("select count(*) from workout_plans where user_id = ? and archived_at is null", Integer.class, owner.getId()));
        }
    }

    @Test void coachContextExposesCurrentIntentWithoutIdentifiersOrHistoricalClaims() throws Exception {
        var owner = user(); var date = LocalDate.of(2026, 1, 1); var now = OffsetDateTime.now();
        var empty = context.getHealthContext(owner, date, date, Set.of(CoachDomain.WORKOUT_PLAN), now);
        assertNull(((CoachDtos.WorkoutPlanContext) empty.data().get(CoachDomain.WORKOUT_PLAN)).plan());
        assertNull(service.editContext(owner).plan());
        var plan = service.create(owner, week(List.of(new WorkoutPlanLineRequest(exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING).getId(), List.of(reps(8)), null))));
        var result = context.getHealthContext(owner, date, date, Set.of(CoachDomain.WORKOUT_PLAN), now);
        assertEquals(Set.of(CoachDomain.WORKOUT_PLAN), result.data().keySet());
        var schedule = ((CoachDtos.WorkoutPlanContext) result.data().get(CoachDomain.WORKOUT_PLAN)).plan();
        assertEquals(plan.startDate(), schedule.startDate());
        var text = json.writeValueAsString(result);
        for (String privateField : List.of("exerciseId", "updateToken", "imageUrl", "user_id", "email")) assertFalse(text.contains(privateField));
        assertEquals(plan.updateToken(), service.editContext(owner).plan().updateToken());
        assertFalse(service.editContext(owner).exercises().isEmpty());
    }

    @Test void saunaOnlyAndMixedSessionsRoundTripAndOldCoachWritesCannotEraseThem() {
        var owner = user();
        var stretch = exercise(ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING);
        var base = week(List.of());
        var days = new ArrayList<>(base.days());
        var sauna = new WorkoutPlanSessionRequest("Sauna", null, List.of(), true, List.of(12, 8));
        var mixed = new WorkoutPlanSessionRequest("Stretch and sauna", null,
            List.of(new WorkoutPlanLineRequest(stretch.getId(), List.of(new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null)), null)), true, List.of(10));
        days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, List.of(sauna, mixed)));
        var request = new WorkoutPlanRequest(base.startDate(), base.reviewDate(), base.notes(), days);
        var saved = service.create(owner, request);
        assertEquals(List.of(12, 8), service.current(owner).orElseThrow().days().getFirst().sessions().getFirst().saunaRoundsMinutes());
        var coach = context.getHealthContext(owner, base.startDate(), base.startDate(), Set.of(CoachDomain.WORKOUT_PLAN), OffsetDateTime.now());
        var planned = ((CoachDtos.WorkoutPlanContext) coach.data().get(CoachDomain.WORKOUT_PLAN)).plan().days().getFirst().sessions();
        assertTrue(planned.getFirst().saunaSession());
        assertEquals(List.of(10), planned.get(1).saunaRoundsMinutes());

        var allRest = base;
        var oldSchema = new CoachWorkoutPlanUpdateRequest(allRest, saved.updateToken(), true, null);
        assertFalse(validator.validate(oldSchema).isEmpty());
        assertThrows(BadRequestException.class, () -> service.updateConfirmed(owner, oldSchema));
        assertEquals(List.of(12, 8), service.current(owner).orElseThrow().days().getFirst().sessions().getFirst().saunaRoundsMinutes());
        var updated = service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(request, saved.updateToken(), true, 1));
        assertEquals(2, updated.days().getFirst().sessions().size());
        for (var invalid : List.of(new WorkoutPlanSessionRequest("Invalid", null, List.of(), true, List.of()),
            new WorkoutPlanSessionRequest("Invalid", null, List.of(), true, List.of(0)),
            new WorkoutPlanSessionRequest("Invalid", null, List.of(), false, List.of(5)))) {
            days.set(0, new WorkoutPlanDayRequest(DayOfWeek.MONDAY, false, null, null, List.of(invalid)));
            var invalidRequest = new WorkoutPlanRequest(base.startDate(), base.reviewDate(), base.notes(), days);
            assertThrows(BadRequestException.class, () -> service.create(owner, invalidRequest));
        }
        var cleared = service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(allRest, updated.updateToken(), true, 1));
        assertTrue(cleared.days().stream().allMatch(WorkoutPlanDay::rest));
    }
    @Test void assessmentUsesOnlyOwnerOwnedDateValidPlanVersionsAndRejectsPlanChanges() {
        var owner = user();
        var other = user();
        var date = LocalDate.of(2026, 9, 14);
        var training = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var saved = service.create(owner, week(List.of(new WorkoutPlanLineRequest(training.getId(), List.of(reps(8)), null))));
        var foreign = service.create(other, week(List.of()));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id in (?, ?)", "2026-09-10 10:00:00", "2026-09-10 10:00:00", saved.id(), foreign.id());
        var general = new CoachingPlan(); general.setUser(owner); general.setGoal("Train consistently");
        general.setStartDate(date.minusDays(7)); general.setPrinciples(List.of()); general.setPriorities(List.of()); general.setActions(List.of());
        coachingPlans.saveAndFlush(general);
        workouts.create(owner, new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(training.getId(), null, null, List.of(reps(8)), null)), null, null, null, null, null, null));
        var before = assessments.getContext(owner, date, null);
        var evidence = json.valueToTree(before).path("weeklyPlan");
        assertEquals("AVAILABLE", evidence.path("evidenceStatus").asText());
        assertFalse(evidence.path("day").path("rest").asBoolean());
        assertEquals(8, evidence.path("day").path("sessions").get(0).path("plannedTargets").get(0).path("segments").get(0).path("repetitions").asInt());
        assertFalse(evidence.toString().contains("exerciseId"));
        var request = new com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.SaveWorkoutAssessmentRequest(8, 6, "Plan aligned.", "Consistent sets.", "Keep recording.", "Repeat next week.", before.planUpdatedAt(), before.workoutContextToken(), true);
        jdbc.update("update workout_plans set updated_at = ?, update_token = ? where id = ?", "2026-09-15 10:00:00", UUID.randomUUID().toString(), saved.id());
        assertThrows(BadRequestException.class, () -> assessments.save(owner, date, null, request));
        assertEquals("HISTORICAL_VERSION_UNAVAILABLE", json.valueToTree(assessments.getContext(owner, date, null)).path("weeklyPlan").path("evidenceStatus").asText());
        assertEquals(10, before.currentAssessment().goalAlignmentScore());
        assertEquals(before.currentAssessment(), assessments.getContext(owner, date, null).currentAssessment());
    }

    @Test void assessmentCandidateQueryHonorsOwnerDatesAndMadridLifecycleBoundaries() {
        var owner = user();
        var date = LocalDate.of(2026, 9, 14);
        var start = date.atStartOfDay(com.jllado.weightcontrol.util.DateTimes.USER_ZONE).toInstant();
        var end = date.plusDays(1).atStartOfDay(com.jllado.weightcontrol.util.DateTimes.USER_ZONE).toInstant();
        var saved = service.create(owner, week(List.of()));
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?", "2026-09-10 10:00:00", "2026-09-10 10:00:00", saved.id());
        assertEquals(1, workoutPlans.findAssessmentCandidates(owner, date, start, end).size());
        assertTrue(workoutPlans.findAssessmentCandidates(user(), date, start, end).isEmpty());
        jdbc.update("update workout_plans set archived_at = ? where id = ?", LocalDateTime.ofInstant(start, ZoneOffset.UTC), saved.id());
        assertEquals(start, workoutPlans.findById(saved.id()).orElseThrow().getArchivedAt());
        assertTrue(workoutPlans.findAssessmentCandidates(owner, date, start, end).isEmpty());
        jdbc.update("update workout_plans set archived_at = ? where id = ?", LocalDateTime.ofInstant(start.plusSeconds(1), ZoneOffset.UTC), saved.id());
        assertEquals(1, workoutPlans.findAssessmentCandidates(owner, date, start, end).size());
        jdbc.update("update workout_plans set created_at = ? where id = ?", LocalDateTime.ofInstant(end, ZoneOffset.UTC), saved.id());
        assertTrue(workoutPlans.findAssessmentCandidates(owner, date, start, end).isEmpty());
        jdbc.update("update workout_plans set created_at = ?, archived_at = null, start_date = ? where id = ?", "2026-09-10 10:00:00", date.plusDays(1), saved.id());
        assertTrue(workoutPlans.findAssessmentCandidates(owner, date, start, end).isEmpty());
        jdbc.update("update workout_plans set start_date = ?, review_date = ? where id = ?", date.minusDays(7), date.minusDays(1), saved.id());
        assertEquals("AVAILABLE", datedEvidence(owner, date).evidenceStatus());
    }

    @Test void editsPreserveDatedTargetsAcrossReviewPostponementAppEditsAndCoachEdits() {
        var owner = user();
        var workoutDay = LocalDate.of(2026, 11, 2); // Monday
        var exercise = exercise(ExerciseTrackingMode.REPS, ExerciseType.TRAINING);
        var scheduled = week(List.of(new WorkoutPlanLineRequest(exercise.getId(), List.of(reps(7)), null)));
        var created = service.create(owner, scheduled);
        // This plan predates version capture and its last known edit predates the workout.
        jdbc.update("update workout_plans set created_at = ?, updated_at = ? where id = ?",
            "2026-09-14 07:00:00", "2026-10-05 07:00:00", created.id());
        var postponed = new WorkoutPlanRequest(scheduled.startDate(), workoutDay.plusWeeks(3), scheduled.notes(), scheduled.days());
        var edited = service.update(owner, created.id(), new WorkoutPlanUpdateRequest(postponed, created.updateToken()));
        jdbc.update("update workout_plans set updated_at = ? where id = ?", "2026-11-02 09:00:00", created.id());
        var targets = datedEvidence(owner, workoutDay);
        assertEquals("AVAILABLE", targets.evidenceStatus());
        assertEquals(scheduled.reviewDate(), targets.reviewDate());
        assertEquals(7, targets.day().sessions().getFirst().plannedTargets().getFirst().segments().getFirst().repetitions());
        var rest = week(List.of());
        var coachEdit = new WorkoutPlanRequest(workoutDay.plusDays(1), postponed.reviewDate(), null, rest.days());
        service.updateConfirmed(owner, new CoachWorkoutPlanUpdateRequest(coachEdit, edited.updateToken(), true, 1));
        jdbc.update("update workout_plans set updated_at = ? where id = ?", "2026-11-09 12:00:00", created.id());
        assertEquals(targets, datedEvidence(owner, workoutDay));
        assertEquals("AMBIGUOUS", datedEvidence(owner, workoutDay.plusWeeks(1)).evidenceStatus());
        assertTrue(datedEvidence(owner, workoutDay.plusWeeks(2)).day().rest());
        assertEquals("HISTORICAL_VERSION_UNAVAILABLE", datedEvidence(owner, scheduled.startDate().plusDays(1)).evidenceStatus());
        assertEquals(2, jdbc.queryForObject("select count(*) from workout_plan_versions where plan_id = ?", Integer.class, created.id()));
    }

    private com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentWeeklyPlanData datedEvidence(User owner, LocalDate date) {
        var start = date.atStartOfDay(com.jllado.weightcontrol.util.DateTimes.USER_ZONE).toInstant();
        var end = date.plusDays(1).atStartOfDay(com.jllado.weightcontrol.util.DateTimes.USER_ZONE).toInstant();
        return WorkoutPlanEvidenceResolver.resolve(date, workoutPlans.findAssessmentCandidates(owner, date, start, end));
    }

    private User user() { var user = new User(); user.setEmail(UUID.randomUUID() + "@example.com"); return users.save(user); }
    private Exercise exercise(ExerciseTrackingMode mode, ExerciseType type) { return exercises.create(new ExerciseRequest("Plan exercise " + UUID.randomUUID(), "Instructions", mode, type, type == ExerciseType.TRAINING && mode != ExerciseTrackingMode.CARDIO ? PrimaryMuscleGroup.CORE : null)); }
    private WorkoutSegmentRequest reps(int count) { return new WorkoutSegmentRequest(count, null, BigDecimal.TEN, null, null, null, null, null, null); }
    private WorkoutPlanRequest week(List<WorkoutPlanLineRequest> lines) {
        var days = Arrays.stream(DayOfWeek.values()).map(day -> new WorkoutPlanDayRequest(day, day != DayOfWeek.MONDAY || lines.isEmpty(), day == DayOfWeek.TUESDAY ? "Recovery" : null, day == DayOfWeek.MONDAY ? lines : List.of())).toList();
        return new WorkoutPlanRequest(LocalDate.of(2026, 9, 14), LocalDate.of(2026, 10, 26), "Six-week commitment", days);
    }
}
