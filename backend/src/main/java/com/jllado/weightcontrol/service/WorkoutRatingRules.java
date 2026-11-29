package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentWeeklyPlanData;
import com.jllado.weightcontrol.domain.WorkoutPlanSessionEvidence;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.WorkoutPlanDay;
import com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/** Rules for a single training day, shared by app and Coach saves. */
public final class WorkoutRatingRules {
    public static final String DESCRIPTION = """
        Alignment: score recorded execution against an outstanding planned session in the recording's configured planning week. The day of the week costs no points. Each planned occurrence earns credit once; match its saved snapshot or a uniquely identifiable manual exercise/sauna roster. Compare positive targets by set or sauna round in order, using the lowest recorded/planned ratio per set, capped at 100%; skipped/missing work gives zero. Score 1 + 9 × mean completion, then average matched recordings and round half up. Extra and outstanding sessions do not dilute a proven match. Uncertain or missing targets score 5. Without a match on a planned rest day, recovery scores 10 and unplanned training scores 3. Recording snapshots can document execution when dated plan evidence is unavailable. Weekly reflections address schedule timing.
        Demand: count completed TRAINING strength sets plus cardio seconds divided by 300. Zero units scores 1. Otherwise start at 2 + floor(units / 3), capped at 9. Ignore warm-ups, stretching, sauna, skips, rest and overall session time. For the latest three matching days in the previous 90 days, compare daily totals per shared exercise and loading basis: reps or seconds, multiplied by recorded positive kg on loaded sets. Average current/prior ratios equally across shared exercises and then days. At or below 75% subtract 1; at or above 125% add 1. No comparable evidence means no adjustment. Clamp to 1–10.""";

    private WorkoutRatingRules() {}

    record Rating(int alignment, int demand, String rationale, String strength, String improvement, String action, String goal) {}
    record Alignment(int score, String goal, String evidence, String action) {}
    private record LoadKey(Long exerciseId, boolean weighted) {}
    record Load(long strengthSets, long cardioSeconds, Map<LoadKey, BigInteger> totals) {
        Set<Long> exerciseIds(boolean weighted) {
            return totals.keySet().stream().filter(key -> key.weighted() == weighted).map(LoadKey::exerciseId).collect(Collectors.toSet());
        }
    }

    static Rating calculate(List<Workout> sessions, AssessmentWeeklyPlanData weekly, Load current, List<List<Workout>> history) {
        var day = new WeeklyWorkoutTargets.Day(sessions.getFirst().getWorkoutDate(), weekly);
        return calculate(sessions, weekly, current, history, WorkoutWeekAllocation.allocate(List.of(day), sessions));
    }

    static Rating calculate(List<Workout> sessions, AssessmentWeeklyPlanData weekly, Load current, List<List<Workout>> history,
                            WorkoutWeekAllocation allocation) {
        double units = current.strengthSets() + current.cardioSeconds() / 300.0;
        var alignment = alignment(sessions, weekly, allocation);
        var comparisons = history.stream().map(WorkoutRatingRules::load)
            .map(prior -> current.totals().entrySet().stream().filter(entry -> prior.totals().containsKey(entry.getKey()))
                .map(entry -> new WorkoutLoadRatio(entry.getValue(), prior.totals().get(entry.getKey()))).toList())
            .filter(ratios -> !ratios.isEmpty()).map(WorkoutLoadRatio::mean).toList();
        int base = units == 0 ? 1 : (int) Math.min(9, 2 + Math.floor(units / 3));
        var ratio = comparisons.isEmpty() ? null : WorkoutLoadRatio.mean(comparisons);
        int adjustment = ratio == null ? 0 : ratio.adjustment();
        String comparison = ratio == null ? "No comparable prior workload."
            : "%s of comparable workload across %d prior day(s).".formatted(ratio.percentage(), comparisons.size());
        return new Rating(alignment.score(), Math.clamp(base + adjustment, 1, 10), alignment.evidence(),
            "%d completed strength set(s), %d recorded cardio second(s).".formatted(current.strengthSets(), current.cardioSeconds()),
            comparison, alignment.action(), alignment.goal());
    }

    static Alignment alignment(List<Workout> sessions, AssessmentWeeklyPlanData weekly, WorkoutWeekAllocation allocation) {
        // A skipped attempt followed by a successful retry on this date still represents one occurrence.
        var byOccurrence = new LinkedHashMap<WorkoutWeekAllocation.OutstandingSession, WorkoutWeekAllocation.Match>();
        for (var workout : sessions) {
            var match = allocation.match(workout);
            if (match != null) byOccurrence.merge(match.occurrence(), match,
                (first, next) -> score(first.completion()) >= score(next.completion()) ? first : next);
        }
        var matched = List.copyOf(byOccurrence.values());
        boolean rest = weekly.day() != null && weekly.day().rest();
        if (rest && matched.stream().noneMatch(match -> match.completion() == null || match.completion() > 0)) {
            boolean trained = sessions.stream().flatMap(workout -> workout.getLines().stream())
                .filter(line -> line.getExercise().getExerciseType() == ExerciseType.TRAINING)
                .flatMap(line -> line.getSegments().stream()).anyMatch(segment -> !segment.isSkipped());
            if (!trained) return new Alignment(10, "Dated weekly rest day", "The planned rest day had no recorded training load.",
                "Continue the planned recovery.");
            if (matched.isEmpty() && sessions.stream().noneMatch(allocation::ambiguous))
                return new Alignment(3, "Dated weekly rest day", "The recorded training did not match an outstanding weekly session.",
                    "Review the training targets for the week.");
        }
        if (!matched.isEmpty()) {
            String detail = null;
            if (matched.size() <= 2 && matched.stream().allMatch(m -> m.completion() != null)) {
                var named = "Target completion was " + matched.stream().map(m -> Math.round(100 * m.completion()) + "% for " + m.displayName())
                    .collect(Collectors.joining(" and ")) + ".";
                if (named.length() <= 160 && named.split("\\s+").length <= 25) detail = named;
            }
            return execution(matched.stream().map(WorkoutWeekAllocation.Match::completion).toList(), "Weekly workout targets", "weekly plan", detail);
        }
        if (weekly.day() == null) {
            var recorded = sessions.stream().filter(workout -> snapshotKey(workout) != null)
                .map(workout -> completion(workout, targets(workout), plannedRounds(workout))).toList();
            if (!recorded.isEmpty()) return execution(recorded, "Recorded session targets", "saved recording", null);
        }
        return new Alignment(5, "No matched workout targets", "No outstanding weekly session could be matched confidently. Alignment is neutral.",
            "Check the planned exercises and record completed sets.");
    }

    private static double score(Double completion) { return completion == null ? 5 : 1 + 9 * completion; }

    private static Alignment execution(List<Double> completions, String goal, String source, String detail) {
        var known = completions.stream().filter(java.util.Objects::nonNull).mapToDouble(Double::doubleValue).average();
        var score = completions.stream().mapToDouble(WorkoutRatingRules::score).average().orElseThrow();
        var evidence = known.isEmpty() ? "The matched session had no quantitative targets. Alignment is neutral."
            : "Compared %d recorded %s against %s targets. Average measured completion was %d%%.".formatted(completions.size(),
                completions.size() == 1 ? "session" : "sessions", source, Math.round(known.getAsDouble() * 100));
        return new Alignment((int) Math.round(score), goal, detail == null ? evidence : detail, "Review the recorded sets against the session targets.");
    }

    static String snapshotKey(Workout workout) {
        if (targets(workout).isEmpty() && plannedRounds(workout).isEmpty()) return null;
        return WorkoutPlanSessionEvidence.orderedKey(workout.getPlannedSessionName(), targets(workout), plannedRounds(workout));
    }

    private static List<WorkoutPlanTargetSnapshot> targets(Workout workout) {
        return workout.getPlannedTargets() == null ? List.of() : workout.getPlannedTargets();
    }

    private static List<Integer> plannedRounds(Workout workout) {
        return workout.getPlannedSaunaRoundsMinutes() == null ? List.of() : workout.getPlannedSaunaRoundsMinutes();
    }

    static boolean matches(Exercise exercise, WorkoutPlanTargetSnapshot target) {
        boolean sameExercise = target.exerciseId() != null ? target.exerciseId().equals(exercise.getId())
            : target.exerciseName().equals(exercise.getName());
        return sameExercise && exercise.getTrackingMode() == target.trackingMode() && exercise.getExerciseType() == target.exerciseType();
    }

    static Double completion(Workout workout, List<WorkoutPlanTargetSnapshot> targets, List<Integer> rounds) {
        var credits = new ArrayList<Double>();
        for (var target : targets) {
            var segments = workout.getLines().stream().filter(line -> matches(line.getExercise(), target))
                .findFirst().map(line -> line.getSegments()).orElse(List.of());
            for (int i = 0; i < target.segments().size(); i++) {
                credits.add(i >= segments.size() || segments.get(i).isSkipped() ? 0.0 : completion(segments.get(i), target.segments().get(i)));
            }
        }
        for (int i = 0; i < rounds.size(); i++) {
            var actual = workout.getSaunaRoundsMinutes();
            credits.add(actual == null || i >= actual.size() ? 0.0 : fraction(actual.get(i), rounds.get(i)));
        }
        return credits.isEmpty() ? null : credits.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }

    private static double completion(WorkoutSegment actual, WorkoutPlanDay.Segment target) {
        return DoubleStream.of(fraction(actual.getRepetitions(), target.repetitions()), fraction(actual.getDurationSeconds(), target.durationSeconds()),
            fraction(actual.getBreaths(), target.breaths()), fraction(actual.getWeight(), target.weight()), fraction(actual.getSpeedKph(), target.speedKph()),
            fraction(actual.getCadenceRpm(), target.cadenceRpm()), fraction(actual.getDistanceKm(), target.distanceKm()),
            fraction(actual.getInclinePercent(), target.inclinePercent()), fraction(actual.getResistanceLevel(), target.resistanceLevel())).min().orElseThrow();
    }

    private static double fraction(Number actual, Number target) {
        if (target == null || target.doubleValue() == 0) return 1;
        return actual == null ? 0 : Math.min(1, actual.doubleValue() / target.doubleValue());
    }

    static Load load(List<Workout> sessions) {
        long sets = 0;
        long seconds = 0;
        var totals = new HashMap<LoadKey, BigInteger>();
        for (var workout : sessions) {
            for (var line : workout.getLines()) {
                var exercise = line.getExercise();
                if (exercise.getExerciseType() != ExerciseType.TRAINING) continue;
                for (var segment : line.getSegments()) {
                    if (segment.isSkipped()) continue;
                    if (exercise.getTrackingMode() == ExerciseTrackingMode.CARDIO) seconds += segment.getDurationSeconds();
                    else sets++;
                    long quantity = exercise.getTrackingMode() == ExerciseTrackingMode.REPS ? segment.getRepetitions() : segment.getDurationSeconds();
                    boolean weighted = segment.getWeight() != null && segment.getWeight().signum() > 0;
                    var amount = BigInteger.valueOf(quantity);
                    if (weighted) amount = amount.multiply(segment.getWeight().movePointRight(2).toBigIntegerExact());
                    totals.merge(new LoadKey(exercise.getId(), weighted), amount, BigInteger::add);
                }
            }
        }
        return new Load(sets, seconds, totals);
    }
}
