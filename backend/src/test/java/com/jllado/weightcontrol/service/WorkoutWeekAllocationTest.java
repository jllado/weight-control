package com.jllado.weightcontrol.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.*;
import com.jllado.weightcontrol.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkoutWeekAllocationTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private static final Instant VERSION = Instant.parse("2026-11-01T12:00:00Z");
    private final WorkoutPlanTargetSnapshot press = target(1, "Press", 8);
    private final WorkoutPlanTargetSnapshot row = target(2, "Row", 10);

    @Test void aMovedPartialSessionIsScoredFromThePlanAndConsumesOnlyOneOccurrence() {
        var monday = day(MONDAY, session("Strength", press, row));
        var tuesday = day(MONDAY.plusDays(1));
        var thursday = day(MONDAY.plusDays(3), session("Strength", press, row));
        var early = workout(tuesday.date(), press, 8);
        var late = workout(thursday.date(), press, 4);
        var duplicate = workout(thursday.date(), press, 8);
        early.setStartTime(LocalTime.NOON);
        late.setStartTime(LocalTime.of(10, 0));
        duplicate.setStartTime(LocalTime.of(12, 0));
        var week = WorkoutWeekAllocation.allocate(List.of(monday, tuesday, thursday), List.of(duplicate, late, early));
        assertThat(week.schedule().credited()).containsExactly(
            new WorkoutWeekAllocation.CreditedSession(MONDAY, early.getWorkoutDate(), 1, "Strength", 50),
            new WorkoutWeekAllocation.CreditedSession(thursday.date(), late.getWorkoutDate(), 1, "Strength", 25));
        assertThat(week.schedule().outstanding()).isEmpty();
        var separateEntity = workout(tuesday.date(), press, 8);
        separateEntity.setSessionReference(early.getSessionReference());
        assertThat(rate(separateEntity, tuesday, week).alignment()).isEqualTo(6);
        assertThat(rate(duplicate, thursday, week).alignment()).isEqualTo(5);
    }

    @Test void identicalOccurrencesPreferTodayThenNearestMissedThenUpcomingAndKeepPositions() {
        var strength = session("Strength", press);
        var monday = day(MONDAY, strength);
        var tuesday = day(MONDAY.plusDays(1), strength, strength);
        var wednesday = day(MONDAY.plusDays(2));
        var friday = day(MONDAY.plusDays(4), strength);
        var first = workout(tuesday.date(), press, 8);
        var second = workout(wednesday.date(), press, 8);
        var third = workout(wednesday.date(), press, 8);
        var fourth = workout(wednesday.date(), press, 8);
        var allocation = WorkoutWeekAllocation.allocate(List.of(monday,tuesday,wednesday,friday), List.of(first, second, third, fourth));
        assertThat(allocation.schedule().credited()).extracting(WorkoutWeekAllocation.CreditedSession::scheduledDate)
            .containsExactly(tuesday.date(), tuesday.date(), monday.date(), friday.date());
        assertThat(allocation.schedule().credited()).extracting(WorkoutWeekAllocation.CreditedSession::position).containsExactly(1,2,1,1);
        assertThat(rate(fourth, wednesday, allocation).alignment()).isEqualTo(10);
    }

    @Test void futurePlanChangesUnknownDatesAndWorkoutsOutsideThePeriodCannotSupplyCredit() {
        var today = day(MONDAY);
        var changed = new WeeklyWorkoutTargets.Day(MONDAY.plusDays(2),
            new AssessmentWeeklyPlanData("AVAILABLE", MONDAY, MONDAY.plusWeeks(2), Instant.parse("2026-11-24T12:00:00Z"),
                new AssessmentPlannedDayData(java.time.DayOfWeek.WEDNESDAY, false, null, List.of(session("Press", press)))));
        var unknown = new WeeklyWorkoutTargets.Day(MONDAY.plusDays(1), new AssessmentWeeklyPlanData("AMBIGUOUS", null, null, null, null));
        var week = WorkoutWeekAllocation.allocate(List.of(today, unknown, changed),
            List.of(workout(MONDAY.minusDays(1), press, 8), workout(MONDAY, press, 8)));
        assertThat(week.schedule().credited()).isEmpty();
        assertThat(week.schedule().outstanding()).containsExactly(new WorkoutWeekAllocation.OutstandingSession(changed.date(), 1, "Press"));
        assertThat(week.schedule().unavailableDates()).containsExactly(unknown.date());
    }

    @Test void aSnapshotDistinguishesPlansWithSimilarExercisesWhileAnUncertainManualMatchRemainsNeutral() {
        var light = session("Light", press);
        var heavy = session("Heavy", target(1, "Press", 20));
        var monday = day(MONDAY, light, heavy);
        var manual = workout(MONDAY, press, 8);
        var guided = workout(MONDAY, press, 10);
        guided.setPlannedSessionName("Heavy");
        guided.setPlannedTargets(heavy.plannedTargets());
        manual.setStartTime(LocalTime.of(8, 0));
        guided.setStartTime(LocalTime.of(19, 0));
        var week = WorkoutWeekAllocation.allocate(List.of(monday), List.of(manual, guided));
        assertThat(week.schedule().credited()).containsExactly(new WorkoutWeekAllocation.CreditedSession(MONDAY, MONDAY, 2, "Heavy", 50));
        assertThat(rate(manual, monday, week).alignment()).isEqualTo(5);
        assertThat(rate(guided, monday, week).alignment()).isEqualTo(6);
    }

    @Test void skippedAttemptLeavesTheOccurrenceForTheNextWorkoutAndAnExtraDoesNotDiluteAlignment() {
        var monday = day(MONDAY, session("Strength", press), session("Rows", row));
        var tuesday = day(MONDAY.plusDays(1));
        var skipped = workout(MONDAY, press, 8);
        skipped.getLines().getFirst().getSegments().getFirst().setSkipped(true);
        var completed = workout(tuesday.date(), press, 8);
        var extra = workout(tuesday.date(), target(3, "Curl", 4), 4);
        var allocation = WorkoutWeekAllocation.allocate(List.of(monday, tuesday), List.of(skipped, completed, extra));
        assertThat(allocation.schedule().credited()).containsExactly(
            new WorkoutWeekAllocation.CreditedSession(MONDAY, tuesday.date(), 1, "Strength", 100));
        assertThat(allocation.schedule().outstanding()).containsExactly(new WorkoutWeekAllocation.OutstandingSession(MONDAY, 2, "Rows"));
        assertThat(rate(skipped, monday, allocation).alignment()).isEqualTo(1);
        var both = List.of(completed, extra);
        assertThat(WorkoutRatingRules.calculate(both, tuesday.evidence(), WorkoutRatingRules.load(both), List.of(), allocation).alignment()).isEqualTo(10);
    }

    @Test void aFutureSlotMustAlreadyBeKnownAtTheRecordedMadridTime() {
        var today = day(MONDAY);
        var original = day(MONDAY.plusDays(2), session("Strength", press));
        var version = Instant.parse("2026-11-23T08:00:00Z"); // 09:00 Madrid
        var future = new WeeklyWorkoutTargets.Day(original.date(), new AssessmentWeeklyPlanData("AVAILABLE", MONDAY, original.date(),
            version, original.evidence().day()));
        var untimed = workout(MONDAY, press, 8);
        var early = workout(MONDAY, press, 8);
        early.setStartTime(LocalTime.of(8, 59));
        var later = workout(MONDAY, press, 8);
        later.setStartTime(LocalTime.of(9, 0));
        var days = List.of(today, future);
        assertThat(WorkoutWeekAllocation.allocate(days, List.of(untimed, early)).schedule().credited()).isEmpty();
        var allocation = WorkoutWeekAllocation.allocate(days, List.of(early, later));
        assertThat(allocation.schedule().credited()).containsExactly(
            new WorkoutWeekAllocation.CreditedSession(future.date(), MONDAY, 1, "Strength", 100));
        assertThat(rate(early, today, allocation).alignment()).isEqualTo(3);
        assertThat(rate(later, today, allocation).alignment()).isEqualTo(10);
    }

    @Test void anIdentifiedPerformedSessionWithNoQuantitativeTargetsHasUnknownCompletion() {
        var unmeasured = new WorkoutPlanTargetSnapshot("Press", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null,
            List.of(), null, 1L);
        var today = day(MONDAY, session("Strength", unmeasured));
        var workout = workout(MONDAY, press, 8);
        var allocation = WorkoutWeekAllocation.allocate(List.of(today), List.of(workout));
        assertThat(allocation.schedule().credited()).containsExactly(new WorkoutWeekAllocation.CreditedSession(MONDAY, MONDAY, 1, "Strength", null));
        assertThat(rate(workout, today, allocation).alignment()).isEqualTo(5);

        var rest = day(MONDAY.plusDays(1));
        var skipped = workout(rest.date(), press, 8);
        skipped.getLines().getFirst().getSegments().getFirst().setSkipped(true);
        var skippedWeek = WorkoutWeekAllocation.allocate(List.of(today, rest), List.of(skipped));
        assertThat(skippedWeek.schedule().credited()).isEmpty();
        assertThat(rate(skipped, rest, skippedWeek).alignment()).isEqualTo(10);
    }

    @Test void aRecordingSnapshotOnAnUnknownDateCanDescribeExecutionButCannotReuseAnOccurrence() {
        var monday = day(MONDAY, session("Strength", press));
        var tuesday = new WeeklyWorkoutTargets.Day(MONDAY.plusDays(1), new AssessmentWeeklyPlanData("AMBIGUOUS", null, null, null, null));
        var scheduled = workout(MONDAY, press, 8);
        var repeated = workout(tuesday.date(), press, 4);
        repeated.setPlannedSessionName("Strength");
        repeated.setPlannedTargets(List.of(press));
        var allocation = WorkoutWeekAllocation.allocate(List.of(monday, tuesday), List.of(scheduled, repeated));
        var rating = rate(repeated, tuesday, allocation);
        assertThat(rating.alignment()).isEqualTo(6);
        assertThat(rating.goal()).isEqualTo("Recorded session targets");
        assertThat(allocation.schedule().credited()).containsExactly(new WorkoutWeekAllocation.CreditedSession(MONDAY, MONDAY, 1, "Strength", 100));
        assertThat(allocation.schedule().unavailableDates()).containsExactly(tuesday.date());
    }

    @Test void aSuccessfulRetryOnTheSameDateRatesItsOccurrenceOnceAndExplainsBothSessions() {
        var today = day(MONDAY, session(null, press), session("Upper back", row));
        var failed = workout(MONDAY, press, 8);
        failed.getLines().getFirst().getSegments().getFirst().setSkipped(true);
        var succeeded = workout(MONDAY, press, 8);
        var partial = workout(MONDAY, row, 5);
        var recordings = List.of(failed, succeeded, partial);
        var allocation = WorkoutWeekAllocation.allocate(List.of(today), recordings);
        var rating = WorkoutRatingRules.calculate(recordings, today.evidence(), WorkoutRatingRules.load(recordings), List.of(), allocation);
        assertThat(allocation.schedule().credited()).hasSize(2);
        assertThat(rating.alignment()).isEqualTo(8);
        assertThat(rating.rationale()).contains("100% for Press", "50% for Upper back");
    }

    @Test void changingFridaySetOrderAddingADuplicateAndRevertingAChangeStartNewOccurrenceHistories() {
        var friday = MONDAY.plusDays(4);
        var plan = new WorkoutPlan();
        plan.setStartDate(MONDAY);
        plan.setReviewDate(friday.plusWeeks(1));
        plan.setCreatedAt(VERSION);
        var steady = planned("Steady", 8);
        var doubled = planned("Repeat", 7);
        var reversed = planned("Ordered sets", 12, 6);
        var priorOrder = planned("Ordered sets", 6, 12);
        var reverted = planned("Reverted", 4);
        setFriday(plan, VERSION, List.of(steady, doubled, doubled, priorOrder, reverted));
        var tuesday = Instant.parse("2026-11-24T07:00:00Z");
        var thursday = Instant.parse("2026-11-26T07:00:00Z");
        plan.getPreviousVersions().add(plan.currentVersion());
        setFriday(plan, tuesday, List.of(doubled, reversed, steady, planned("Reverted", 8)));
        plan.getPreviousVersions().add(plan.currentVersion());
        setFriday(plan, thursday, List.of(doubled, reversed, steady, doubled, reverted));
        var days = WeeklyWorkoutTargetService.days(new PlanningWeekService.Period(MONDAY, friday), List.of(plan));
        assertThat(days.getLast().knownSince()).containsExactly(VERSION, tuesday, VERSION, thursday, thursday);
        assertThat(days.getLast().evidence().updatedAt()).isEqualTo(thursday);

        var mondayAttempts = List.of(steady, doubled, doubled, reversed, reverted).stream().map(session -> {
            var logged = workout(MONDAY, press, 12);
            logged.setPlannedSessionName(session.name());
            logged.setPlannedTargets(session.lines().stream().map(WorkoutPlanSessionEvidence::snapshot).toList());
            return logged;
        }).toList();
        var allocation = WorkoutWeekAllocation.allocate(days, mondayAttempts);
        assertThat(allocation.schedule().credited()).extracting(WorkoutWeekAllocation.CreditedSession::position).containsExactly(3, 1);
        assertThat(allocation.schedule().outstanding()).extracting(WorkoutWeekAllocation.OutstandingSession::position).containsExactly(2, 4, 5);
    }

    @Test void reversedSetTargetsShareALegacyKeyButAreDifferentManualAndSnapshotCandidates() {
        var first = planned("Press", 4, 12);
        var second = planned("Press", 12, 4);
        var forward = WorkoutPlanSessionEvidence.snapshot(first.lines().getFirst());
        var reverse = WorkoutPlanSessionEvidence.snapshot(second.lines().getFirst());
        var early = session("Press", forward);
        var late = session("Press", reverse);
        assertThat(early.sessionKey()).isEqualTo("756d0c15c7a32d657298699760c458ee").isEqualTo(late.sessionKey());
        var monday = day(MONDAY, early, late, late);
        var manual = workout(MONDAY, press, 12);
        var selected = workout(MONDAY, press, 12);
        selected.setPlannedSessionName("Press");
        selected.setPlannedTargets(List.of(reverse));
        var allocation = WorkoutWeekAllocation.allocate(List.of(monday), List.of(manual, selected));
        assertThat(rate(manual, monday, allocation).alignment()).isEqualTo(5);
        assertThat(rate(selected, monday, allocation).alignment()).isEqualTo(6);
        assertThat(allocation.schedule().credited()).containsExactly(new WorkoutWeekAllocation.CreditedSession(MONDAY, MONDAY, 2, "Press", 50));
        assertThat(allocation.schedule().outstanding()).extracting(WorkoutWeekAllocation.OutstandingSession::position).containsExactly(1, 3);
    }

    @Test void aDistinctExtraExerciseDoesNotEraseAnIdentifiablePartialExecution() {
        var monday = day(MONDAY, session("Strength", press, row));
        var tuesday = day(MONDAY.plusDays(1));
        var actual = workout(tuesday.date(), press, 8);
        actual.getLines().addAll(workout(tuesday.date(), target(3, "Curl", 10), 10).getLines());
        var days = List.of(monday, tuesday);
        var week = WorkoutWeekAllocation.allocate(days, List.of(actual));
        assertThat(rate(actual, tuesday, week).alignment()).isEqualTo(6);
        assertThat(week.schedule().credited()).containsExactly(new WorkoutWeekAllocation.CreditedSession(MONDAY, tuesday.date(), 1, "Strength", 50));
        assertThat(week.schedule().outstanding()).isEmpty();
        var competing = day(MONDAY, session("Strength", press, row), session("Other", press, target(4, "Squat", 8)));
        var ambiguous = WorkoutWeekAllocation.allocate(List.of(competing, tuesday), List.of(actual));
        assertThat(rate(actual, tuesday, ambiguous).alignment()).isEqualTo(5);
        assertThat(ambiguous.schedule().credited()).isEmpty();
        assertThat(ambiguous.schedule().outstanding()).hasSize(2);

        var warmup = new WorkoutPlanTargetSnapshot("Warm-up", null, ExerciseTrackingMode.REPS, ExerciseType.WARM_UP, null, null,
            press.segments(), null, 5L);
        var warmupAndCurl = workout(tuesday.date(), warmup, 8);
        warmupAndCurl.getLines().addAll(workout(tuesday.date(), target(3, "Curl", 10), 10).getLines());
        var sharedWarmup = WorkoutWeekAllocation.allocate(List.of(day(MONDAY, session("Strength", warmup, press)), tuesday), List.of(warmupAndCurl));
        assertThat(sharedWarmup.schedule().credited()).isEmpty();
        assertThat(sharedWarmup.schedule().outstanding()).hasSize(1);
    }

    @Test void continuousWalkingAndPartiallyLoadedDipsCountTowardTheMatchedWorkout() {
        var catCow = warmup(10, "Cat-cow", 10);
        var bigThree = warmup(11, "McGill Big Three", 6);
        var curls = withSegments(target(12, "Curl", 20), rep(20, 14), rep(20, 16), rep(20, 20), rep(20, 20));
        var dips = withSegments(target(13, "Weighted dip", 20), rep(20, 0), rep(20, 6), rep(20, 7.25), rep(20, 7.25));
        var bands = repeatedTarget(14, "Band pull-aparts", 4, 20);
        var walk = new WorkoutPlanTargetSnapshot("Indoor walking", null, ExerciseTrackingMode.CARDIO, ExerciseType.TRAINING,
            null, null, List.of(timed(600, 6), timed(300, 7), timed(300, 8)), null, 15L);
        var stretches = new WorkoutPlanTargetSnapshot("Stretching", null, ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING,
            null, StretchingUnit.BREATHS, Collections.nCopies(6, new WorkoutPlanDay.Segment(null, null, null, null, null, null, null, null, 2)), null, 16L);
        var curlTarget = session("Curl", catCow, bigThree, curls, dips, bands, walk, stretches);
        var core = List.of(
            secondsTarget(17, "Plank", 3, 90), secondsTarget(18, "Side plank right", 3, 30),
            repeatedTarget(19, "Side plank hip dips right", 3, 10), secondsTarget(20, "Side plank left", 3, 30),
            repeatedTarget(21, "Side plank hip dips left", 3, 10), repeatedTarget(22, "Crunch", 3, 20),
            repeatedTarget(23, "Side jackknife right", 3, 10), repeatedTarget(24, "Side jackknife left", 3, 10));
        var plankTargets = new ArrayList<>(List.of(catCow, bigThree));
        plankTargets.addAll(core);
        plankTargets.add(new WorkoutPlanTargetSnapshot("Outdoor walking", null, ExerciseTrackingMode.CARDIO,
            ExerciseType.TRAINING, null, null, List.of(timed(1800, 0)), null, 25L));
        plankTargets.add(stretches);
        var today = day(MONDAY, curlTarget, session("Plank", plankTargets.toArray(WorkoutPlanTargetSnapshot[]::new)));
        var curl = workout(MONDAY, catCow, 10);
        curl.setPlannedSessionName("Curl");
        curl.setPlannedTargets(curlTarget.plannedTargets());
        curl.getLines().addAll(workout(MONDAY, bigThree, 6).getLines());
        curl.getLines().add(recordedLine(curls, rep(20, 14), rep(20, 16), rep(20, 20)));
        curl.getLines().add(recordedLine(dips, rep(20, 0), rep(20, 0), rep(15, 0)));
        var walking = recordedLine(walk, timed(1200, 0));
        walking.getSegments().getFirst().setDistanceKm(new BigDecimal("2.11"));
        curl.getLines().add(walking);

        var alone = rate(curl, today, WorkoutWeekAllocation.allocate(List.of(today), List.of(curl)));
        assertThat(alone.alignment()).isEqualTo(4);
        assertThat(alone.demand()).isEqualTo(5);
        assertThat(alone.rationale()).contains("55/80 reps", "20/20 min", "Band pull-aparts", "unverified");

        var plank = new Workout();
        plank.setWorkoutDate(MONDAY);
        plank.setPlannedSessionName("Plank");
        plank.setPlannedTargets(plankTargets);
        for (var target : core) {
            plank.getLines().add(recordedLine(target, target.segments().get(0), target.segments().get(1)));
        }
        var recordings = List.of(curl, plank);
        var both = WorkoutRatingRules.calculate(recordings, today.evidence(), WorkoutRatingRules.load(recordings), List.of(),
            WorkoutWeekAllocation.allocate(List.of(today), recordings));
        assertThat(both.alignment()).isEqualTo(5);
        assertThat(both.demand()).isEqualTo(9);
        assertThat(both.rationale()).contains("36% for Curl", "48% for Plank");
    }

    private static WorkoutPlanTargetSnapshot secondsTarget(long id, String name, int sets, int seconds) {
        return new WorkoutPlanTargetSnapshot(name, null, ExerciseTrackingMode.SECONDS, ExerciseType.TRAINING,
            null, null, Collections.nCopies(sets, timed(seconds, 0)), null, id);
    }

    private static WorkoutPlanTargetSnapshot repeatedTarget(long id, String name, int sets, int reps) {
        return new WorkoutPlanTargetSnapshot(name, null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING,
            null, null, Collections.nCopies(sets, rep(reps, 0)), null, id);
    }

    private static WorkoutPlanTargetSnapshot withSegments(WorkoutPlanTargetSnapshot target, WorkoutPlanDay.Segment... segments) {
        return new WorkoutPlanTargetSnapshot(target.exerciseName(), null, target.trackingMode(), target.exerciseType(),
            null, null, List.of(segments), null, target.exerciseId());
    }

    private static WorkoutPlanDay.Segment rep(int count, double kg) {
        return new WorkoutPlanDay.Segment(count, null, kg == 0 ? null : BigDecimal.valueOf(kg), null, null, null, null, null, null);
    }

    private static WorkoutPlanDay.Segment timed(int seconds, int kph) {
        return new WorkoutPlanDay.Segment(null, seconds, null, kph == 0 ? null : BigDecimal.valueOf(kph), null, null, null, null, null);
    }

    private static WorkoutLine recordedLine(WorkoutPlanTargetSnapshot target, WorkoutPlanDay.Segment... values) {
        var line = workout(MONDAY, target, 1).getLines().getFirst();
        line.getSegments().clear();
        for (var value : values) {
            var set = new WorkoutSegment();
            set.setRepetitions(value.repetitions());
            set.setDurationSeconds(value.durationSeconds());
            set.setWeight(value.weight());
            set.setSpeedKph(value.speedKph());
            line.getSegments().add(set);
        }
        return line;
    }

    private static WorkoutPlanTargetSnapshot warmup(long id, String name, int reps) {
        return new WorkoutPlanTargetSnapshot(name, null, ExerciseTrackingMode.REPS, ExerciseType.WARM_UP,
            null, null, List.of(rep(reps, 0)), null, id);
    }

    private static WorkoutPlanDay.Session planned(String name, Integer... reps) {
        var segments = java.util.Arrays.stream(reps).map(count -> new WorkoutPlanDay.Segment(count, null, null, null, null,
            null, null, null, null)).toList();
        var target = new WorkoutPlanDay.Target(1L, "Press", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, segments,
            StretchingUnit.SECONDS);
        return new WorkoutPlanDay.Session(name, null, List.of(target));
    }

    private static void setFriday(WorkoutPlan plan, Instant updated, List<WorkoutPlanDay.Session> sessions) {
        plan.setUpdatedAt(updated);
        plan.setDays(java.util.Arrays.stream(java.time.DayOfWeek.values()).map(day -> day == java.time.DayOfWeek.FRIDAY
            ? new WorkoutPlanDay(day, false, sessions) : new WorkoutPlanDay(day, true, List.of())).toList());
    }

    private static WorkoutRatingRules.Rating rate(Workout workout, WeeklyWorkoutTargets.Day day, WorkoutWeekAllocation allocation) {
        var sessions = List.of(workout);
        return WorkoutRatingRules.calculate(sessions, day.evidence(), WorkoutRatingRules.load(sessions), List.of(), allocation);
    }

    private static WeeklyWorkoutTargets.Day day(LocalDate date, AssessmentPlannedSessionData... sessions) {
        return new WeeklyWorkoutTargets.Day(date, new AssessmentWeeklyPlanData("AVAILABLE", MONDAY.minusWeeks(1), MONDAY.plusWeeks(2),
            VERSION, new AssessmentPlannedDayData(date.getDayOfWeek(), sessions.length == 0, null, List.of(sessions))));
    }

    private static AssessmentPlannedSessionData session(String name, WorkoutPlanTargetSnapshot... targets) {
        return new AssessmentPlannedSessionData(name, null, WorkoutPlanSessionEvidence.key(name, List.of(targets), List.of()),
            List.of(targets), false, List.of());
    }

    private static WorkoutPlanTargetSnapshot target(long id, String name, int reps) {
        return new WorkoutPlanTargetSnapshot(name, null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null,
            List.of(new WorkoutPlanDay.Segment(reps,null,null,null,null,null,null,null,null)), null, id);
    }

    private static Workout workout(LocalDate date, WorkoutPlanTargetSnapshot target, int reps) {
        var workout = new Workout();
        workout.setWorkoutDate(date);
        var exercise = new Exercise();
        exercise.setId(target.exerciseId());
        exercise.setName(target.exerciseName());
        exercise.setExerciseType(target.exerciseType());
        exercise.setTrackingMode(target.trackingMode());
        var line = new WorkoutLine();
        line.setExercise(exercise);
        var set = new WorkoutSegment();
        set.setRepetitions(reps);
        line.getSegments().add(set);
        workout.getLines().add(line);
        return workout;
    }
}
