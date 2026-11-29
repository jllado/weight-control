package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;

import com.jllado.weightcontrol.domain.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WorkoutTargetCompletionTest {
    @Test void continuousWalkingReceivesFullDurationCreditWithoutInferringDifferentPacesFromTotalDistance() {
        var walk = target("Walk", ExerciseTrackingMode.CARDIO, interval(600, 5), interval(300, 6), interval(300, 7));
        var continuous = recordedTime(1200, null);
        continuous.setDistanceKm(new BigDecimal("2.11"));
        var workout = workout(walk, continuous);

        var result = WorkoutTargetCompletion.evaluate(workout, List.of(walk), List.of());
        assertEquals(0.5, result.completion(), 1e-10);
        assertEquals(new WorkoutTargetCompletion.ExerciseEvidence("Walk", 1200, 1200, "seconds", Set.of("pace"), false, true),
            result.exercises().getFirst());
    }

    @Test void dipsScoreDocumentedRepetitionsSeparatelyFromMissingExternalLoadsAndUnperformedSets() {
        var dips = target("Dips", ExerciseTrackingMode.REPS, reps(20, null), reps(20, 10), reps(20, 10), reps(20, 10));
        var workout = workout(dips, recordedReps(20, null), recordedReps(20, null), recordedReps(15, null));

        var result = WorkoutTargetCompletion.evaluate(workout, List.of(dips), List.of());
        assertEquals((1 + 0.5 + 0.75 * 0.5) / 4, result.completion(), 1e-10);
        assertEquals(new WorkoutTargetCompletion.ExerciseEvidence("Dips", 55, 80, "reps", Set.of("load"), false, true),
            result.exercises().getFirst());
    }

    @Test void explicitSkippedIntervalSeparatesTheTimedBlocksAndLowerMeasuredSpeedIsPartial() {
        var walk = target("Walk", ExerciseTrackingMode.CARDIO, interval(100, 5), interval(100, 5), interval(100, 5));
        var skipped = new WorkoutSegment();
        skipped.setSkipped(true);
        var workout = workout(walk, recordedTime(200, 5), skipped, recordedTime(60, 4));
        var result = WorkoutTargetCompletion.evaluate(workout, List.of(walk), List.of());

        assertEquals((1 + 0.6 * 0.9) / 3, result.completion(), 1e-10);
        assertEquals(new WorkoutTargetCompletion.ExerciseEvidence("Walk", 160, 300, "seconds", Set.of(), false, true),
            result.exercises().getFirst());
    }

    @Test void extraRepsInOneSetCannotCompleteAnotherSetAndActualWorkCannotCompleteAnUnrelatedExercise() {
        var row = target("Row", ExerciseTrackingMode.REPS, reps(8, null), reps(8, null));
        var pull = target("Pull-apart", ExerciseTrackingMode.REPS, reps(8, null));
        var result = WorkoutTargetCompletion.evaluate(workout(row, recordedReps(16, null)), List.of(row, pull), List.of());

        assertEquals(1.0 / 3, result.completion(), 1e-10);
        assertEquals(8, result.exercises().getFirst().achieved());
        assertTrue(result.exercises().getLast().omitted());
    }

    @Test void repeatedMatchingLinesAreEachConsumedAtMostOnce() {
        var row = target("Row", ExerciseTrackingMode.REPS, reps(8, null));
        var first = workout(row, recordedReps(4, null));
        var second = workout(row, recordedReps(8, null));
        first.setLines(List.of(first.getLines().getFirst(), second.getLines().getFirst()));
        var result = WorkoutTargetCompletion.evaluate(first, List.of(row, row, row), List.of());

        assertEquals(0.5, result.completion(), 1e-10);
        assertEquals(List.of(4.0, 8.0, 0.0), result.exercises().stream().map(WorkoutTargetCompletion.ExerciseEvidence::achieved).toList());
    }

    @Test void splitOrClippedDistanceDoesNotProveHowMuchWasRecordedWithinAnInterval() {
        var goal = new WorkoutPlanDay.Segment(null, 600, null, null, null, decimal(2), null, null, null);
        var walk = target("Walk", ExerciseTrackingMode.CARDIO, goal);
        var measured = recordedTime(1200, null);
        measured.setDistanceKm(decimal(2));
        var workout = workout(walk, measured);
        var clipped = WorkoutTargetCompletion.evaluate(workout, List.of(walk), List.of());

        assertEquals(0.5, clipped.completion(), 1e-10);
        assertEquals(Set.of("distance"), clipped.exercises().getFirst().missingIntensity());
        measured.setDurationSeconds(600);
        assertEquals(1, WorkoutTargetCompletion.evaluate(workout, List.of(walk), List.of()).completion(), 1e-10);
    }

    @Test void partialMeasuredLoadCombinesWithRepetitionsAndExtraWorkCannotRaiseTheTargetCeiling() {
        var press = target("Press", ExerciseTrackingMode.REPS, reps(10, 20));
        var partial = WorkoutTargetCompletion.evaluate(workout(press, recordedReps(5, 10)), List.of(press), List.of());
        assertEquals(0.375, partial.completion(), 1e-10);
        assertFalse(partial.exercises().getFirst().intensityUnconfirmed());
        var extra = WorkoutTargetCompletion.evaluate(workout(press, recordedReps(15, 30)), List.of(press), List.of());
        assertEquals(1, extra.completion(), 1e-10);
        assertEquals(10, extra.exercises().getFirst().achieved());
        assertFalse(extra.exercises().getFirst().partial());
    }

    @Test void intensityOnlyAndSaunaTargetsRetainTheirMeasuredFractionsAndEmptyTargetsRemainUnknown() {
        var resistance = new WorkoutPlanDay.Segment(null, null, null, null, null, null, null, 8, null);
        var cycle = target("Cycle", ExerciseTrackingMode.CARDIO, resistance);
        var actual = recordedTime(60, null);
        actual.setResistanceLevel(4);
        var workout = workout(cycle, actual);
        workout.setSaunaRoundsMinutes(List.of(3, 12));
        var result = WorkoutTargetCompletion.evaluate(workout, List.of(cycle), List.of(6, 6));
        assertEquals((0.5 + 0.5 + 1) / 3, result.completion(), 1e-10);
        assertNull(WorkoutTargetCompletion.evaluate(workout, List.of(), List.of()).completion());
    }

    @Test void breathTargetsUseTheRecordedBreathCount() {
        var hold = new WorkoutPlanDay.Segment(null, null, null, null, null, null, null, null, 6);
        var stretch = new WorkoutPlanTargetSnapshot("Stretch", null, ExerciseTrackingMode.SECONDS, ExerciseType.STRETCHING,
            null, StretchingUnit.BREATHS, List.of(hold));
        var set = new WorkoutSegment();
        set.setBreaths(3);
        var result = WorkoutTargetCompletion.evaluate(workout(stretch, set), List.of(stretch), List.of());

        assertEquals(0.5, result.completion(), 1e-10);
        assertEquals(new WorkoutTargetCompletion.ExerciseEvidence("Stretch", 3, 6, "breaths", Set.of(), false, true),
            result.exercises().getFirst());
    }

    @Test void missingMetricsAppearInStableOrderWhileRecordedMetricsStayOutOfTheList() {
        var interval = new WorkoutPlanDay.Segment(null, 60, null, null, decimal(65), decimal(1), decimal(5), 3, null);
        var cycle = new WorkoutPlanTargetSnapshot("Elliptical", null, ExerciseTrackingMode.CARDIO, ExerciseType.TRAINING,
            CardioMetric.CADENCE_RPM, null, List.of(interval));
        var set = recordedTime(60, null);
        set.setResistanceLevel(3);
        var result = WorkoutTargetCompletion.evaluate(workout(cycle, set), List.of(cycle), List.of());

        assertEquals(List.of("cadence", "incline", "distance"), List.copyOf(result.exercises().getFirst().missingIntensity()));
    }

    private static WorkoutPlanDay.Segment interval(int seconds, Integer speed) {
        return new WorkoutPlanDay.Segment(null, seconds, null, decimal(speed), null, null, null, null, null);
    }

    private static WorkoutPlanDay.Segment reps(int count, Integer load) {
        return new WorkoutPlanDay.Segment(count, null, decimal(load), null, null, null, null, null, null);
    }

    private static BigDecimal decimal(Integer value) { return value == null ? null : BigDecimal.valueOf(value); }

    private static WorkoutPlanTargetSnapshot target(String name, ExerciseTrackingMode mode, WorkoutPlanDay.Segment... sets) {
        return new WorkoutPlanTargetSnapshot(name, null, mode, ExerciseType.TRAINING, null, null, List.of(sets));
    }

    private static WorkoutSegment recordedTime(int seconds, Integer speed) {
        var set = new WorkoutSegment();
        set.setDurationSeconds(seconds);
        set.setSpeedKph(decimal(speed));
        return set;
    }

    private static WorkoutSegment recordedReps(int count, Integer load) {
        var set = new WorkoutSegment();
        set.setRepetitions(count);
        set.setWeight(decimal(load));
        return set;
    }

    private static Workout workout(WorkoutPlanTargetSnapshot target, WorkoutSegment... sets) {
        var exercise = new Exercise();
        exercise.setExerciseType(target.exerciseType());
        exercise.setTrackingMode(target.trackingMode());
        exercise.setCardioMetric(target.cardioMetric());
        exercise.setName(target.exerciseName());
        var line = new WorkoutLine();
        line.setExercise(exercise);
        line.setSegments(List.of(sets));
        var workout = new Workout();
        workout.setLines(List.of(line));
        return workout;
    }
}
