package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutPlanDay.Segment;
import com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

final class WorkoutTargetCompletion {
    record Result(Double completion, List<ExerciseEvidence> exercises) {}
    record ExerciseEvidence(String name, double achieved, double prescribed, String unit, Set<String> missingIntensity,
                            boolean omitted, boolean partial) {
        boolean intensityUnconfirmed() { return !missingIntensity.isEmpty(); }
    }

    private WorkoutTargetCompletion() {}

    static Result evaluate(Workout workout, List<WorkoutPlanTargetSnapshot> targets, List<Integer> rounds) {
        double credit = 0;
        int slots = rounds.size();
        var evidence = new ArrayList<ExerciseEvidence>();
        var used = new HashSet<WorkoutLine>();
        for (var target : targets) {
            if (target.segments().isEmpty()) continue;
            var line = workout.getLines().stream()
                .filter(candidate -> !used.contains(candidate) && WorkoutRatingRules.matches(candidate.getExercise(), target))
                .findFirst().orElse(null);
            List<WorkoutSegment> sets = List.of();
            if (line != null) {
                sets = line.getSegments();
                used.add(line);
            }
            var score = new ExerciseScore(target, sets);
            credit += Math.min(score.credit, target.segments().size());
            slots += target.segments().size();
            evidence.add(score.evidence(target.exerciseName(), sets));
        }
        var actualRounds = workout.getSaunaRoundsMinutes();
        if (actualRounds != null) {
            for (int i = 0; i < Math.min(rounds.size(), actualRounds.size()); i++)
                credit += Math.min(1, actualRounds.get(i).doubleValue() / rounds.get(i));
        }
        return new Result(slots == 0 ? null : credit / slots, List.copyOf(evidence));
    }

    private enum Quantity {
        REPS("reps", Segment::repetitions, WorkoutSegment::getRepetitions),
        SECONDS("seconds", Segment::durationSeconds, WorkoutSegment::getDurationSeconds),
        BREATHS("breaths", Segment::breaths, WorkoutSegment::getBreaths),
        DISTANCE("km", Segment::distanceKm, WorkoutSegment::getDistanceKm),
        SETS("sets", ignored -> 1, ignored -> 1);

        final String unit;
        final Function<Segment, Number> goal;
        final Function<WorkoutSegment, Number> actual;

        Quantity(String unit, Function<Segment, Number> goal, Function<WorkoutSegment, Number> actual) {
            this.unit = unit;
            this.goal = goal;
            this.actual = actual;
        }

        static Quantity of(Segment target) {
            for (var quantity : values()) {
                var value = quantity.goal.apply(target);
                if (value != null && value.doubleValue() > 0) return quantity;
            }
            return SETS;
        }
    }

    private static final class ExerciseScore {
        private final Quantity quantity;
        private final int slots;
        private double achieved;
        private double prescribed;
        private double credit;
        private final Set<String> missingIntensity = new LinkedHashSet<>();
        private boolean belowTarget;

        ExerciseScore(WorkoutPlanTargetSnapshot target, List<WorkoutSegment> sets) {
            var goals = target.segments();
            slots = goals.size();
            var first = Quantity.of(goals.getFirst());
            quantity = goals.stream().allMatch(goal -> Quantity.of(goal) == first) ? first : Quantity.SETS;
            for (var goal : goals) prescribed += quantity.goal.apply(goal).doubleValue();
            if (quantity == Quantity.SECONDS && target.trackingMode() == ExerciseTrackingMode.CARDIO) {
                timedCardio(goals, sets);
            } else {
                for (int i = 0; i < Math.min(slots, sets.size()); i++) {
                    var set = sets.get(i);
                    if (!set.isSkipped()) scoreSet(goals.get(i), set);
                }
            }
        }

        private void scoreSet(Segment goal, WorkoutSegment set) {
            Quantity measure = Quantity.of(goal);
            double target = measure.goal.apply(goal).doubleValue();
            var value = measure.actual.apply(set);
            double amount = Math.min(target, value == null ? 0 : value.doubleValue());
            achieved += quantity == Quantity.SETS ? 1 : amount;
            belowTarget |= amount < target;
            addCredit(amount / target, goal, set, measure, set.getDistanceKm(), goal.distanceKm());
        }

        // A recorded Skip fixes its planned position. Pool seconds only between those boundaries.
        private void timedCardio(List<Segment> goals, List<WorkoutSegment> sets) {
            int start = 0;
            for (int i = 0; i < Math.min(goals.size(), sets.size()); i++) {
                if (sets.get(i).isSkipped()) {
                    timedBlock(goals.subList(start, i), sets.subList(start, i));
                    start = i + 1;
                }
            }
            timedBlock(goals.subList(start, goals.size()), sets.subList(start, sets.size()));
        }

        private void timedBlock(List<Segment> goals, List<WorkoutSegment> sets) {
            int index = 0;
            int usedSeconds = 0;
            for (Segment goal : goals) {
                int remaining = goal.durationSeconds();
                while (remaining > 0 && index < sets.size()) {
                    var set = sets.get(index);
                    int seconds = set.isSkipped() || set.getDurationSeconds() == null ? 0 : set.getDurationSeconds();
                    int taken = Math.min(remaining, seconds - usedSeconds);
                    if (taken > 0) {
                        double share = (double) taken / goal.durationSeconds();
                        // A single total distance does not establish the distance of each split interval.
                        boolean split = usedSeconds > 0 || taken < seconds;
                        var measuredDistance = split ? null : set.getDistanceKm();
                        Double expectedDistance = goal.distanceKm() == null ? null : goal.distanceKm().doubleValue() * share;
                        addCredit(share, goal, set, Quantity.SECONDS, measuredDistance, expectedDistance);
                        achieved += taken;
                    }
                    remaining -= taken;
                    usedSeconds += taken;
                    if (usedSeconds == seconds) {
                        index++;
                        usedSeconds = 0;
                    }
                }
            }
        }

        private void addCredit(double amountFraction, Segment goal, WorkoutSegment set, Quantity measure,
                               Number distance, Number targetDistance) {
            var intensity = new Intensity(missingIntensity);
            intensity.compare("load", set.getWeight(), goal.weight());
            intensity.compare("pace", set.getSpeedKph(), goal.speedKph());
            intensity.compare("cadence", set.getCadenceRpm(), goal.cadenceRpm());
            intensity.compare("incline", set.getInclinePercent(), goal.inclinePercent());
            intensity.compare("resistance", set.getResistanceLevel(), goal.resistanceLevel());
            if (measure != Quantity.DISTANCE) intensity.compare("distance", distance, targetDistance);
            belowTarget |= intensity.ratio < 1;
            // Legacy intensity-only targets use their measured ratio without a quantity bonus.
            credit += amountFraction * (measure == Quantity.SETS ? intensity.ratio : (1 + intensity.ratio) / 2);
        }

        private ExerciseEvidence evidence(String name, List<WorkoutSegment> sets) {
            boolean omitted = sets.stream().noneMatch(set -> !set.isSkipped());
            return new ExerciseEvidence(name, achieved, prescribed, quantity.unit, Collections.unmodifiableSet(missingIntensity),
                omitted, !omitted && (belowTarget || achieved < prescribed));
        }
    }

    private static final class Intensity {
        double ratio = 1;
        final Set<String> missing;

        Intensity(Set<String> missing) { this.missing = missing; }

        void compare(String name, Number measured, Number target) {
            if (target == null || target.doubleValue() <= 0) return;
            if (measured == null) missing.add(name);
            ratio = Math.min(ratio, measured == null ? 0 : measured.doubleValue() / target.doubleValue());
        }
    }
}
