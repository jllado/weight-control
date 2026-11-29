package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentPlannedSessionData;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutPlanSessionEvidence;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class WorkoutWeekAllocation {
    public record CreditedSession(LocalDate scheduledDate, LocalDate recordedDate, int position, String name, Integer completionPercent) {}
    public record OutstandingSession(LocalDate scheduledDate, int position, String name) {}
    public record ScheduleEvidence(List<CreditedSession> credited, List<OutstandingSession> outstanding, List<LocalDate> unavailableDates) {
        public ScheduleEvidence {
            credited = List.copyOf(credited);
            outstanding = List.copyOf(outstanding);
            unavailableDates = List.copyOf(unavailableDates);
        }
    }

    record Match(OutstandingSession occurrence, String displayName, WorkoutTargetCompletion.Result execution) {
        Double completion() { return execution.completion(); }
    }
    private record Occurrence(LocalDate date, int position, Instant knownSince, AssessmentPlannedSessionData session,
                              String orderedKey, String prescriptionKey) {
        OutstandingSession identity() { return new OutstandingSession(date, position, session.name()); }

        String displayName() {
            if (session.name() != null) return session.name();
            var targets = session.plannedTargets();
            if (targets.isEmpty()) return "Sauna";
            return targets.stream().filter(t -> t.exerciseType() == ExerciseType.TRAINING).findFirst().orElse(targets.getFirst()).exerciseName();
        }

        boolean knownAt(LocalDate actual, Instant started) {
            return !date.isAfter(actual) || knownSince != null && !knownSince.isAfter(started);
        }
    }

    private final Map<String, Match> matches;
    private final Set<String> ambiguous;
    private final ScheduleEvidence schedule;

    private WorkoutWeekAllocation(Map<String, Match> matches, Set<String> ambiguous, ScheduleEvidence schedule) {
        this.matches = Map.copyOf(matches);
        this.ambiguous = Set.copyOf(ambiguous);
        this.schedule = schedule;
    }

    /** The supplied days constitute one owner's single historical planning period, including shortened weeks. */
    public static WorkoutWeekAllocation allocate(List<WeeklyWorkoutTargets.Day> days, List<Workout> recorded) {
        var occurrences = new ArrayList<Occurrence>();
        var dates = new HashSet<LocalDate>();
        var unavailable = new ArrayList<LocalDate>();
        for (var day : days.stream().sorted(Comparator.comparing(WeeklyWorkoutTargets.Day::date)).toList()) {
            dates.add(day.date());
            if (!day.evidence().evidenceStatus().equals("AVAILABLE")) {
                unavailable.add(day.date());
                continue;
            }
            var sessions = day.evidence().day().sessions();
            for (int i = 0; i < sessions.size(); i++) {
                var session = sessions.get(i);
                occurrences.add(new Occurrence(day.date(), i + 1, day.occurrenceKnownSince(i), session,
                    WorkoutPlanSessionEvidence.orderedKey(session.name(), session.plannedTargets(), session.saunaRoundsMinutes()),
                    WorkoutPlanSessionEvidence.prescriptionKey(session.name(), session.plannedTargets(), session.saunaRoundsMinutes())));
            }
        }

        var matched = new HashMap<String, Match>();
        var ambiguous = new HashSet<String>();
        var credited = new ArrayList<CreditedSession>();
        var order = Comparator.comparing(Workout::getWorkoutDate)
            .thenComparing(Workout::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Workout::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Workout::getId, Comparator.nullsLast(Comparator.naturalOrder()));
        for (var workout : recorded.stream().filter(w -> dates.contains(w.getWorkoutDate())).sorted(order).toList()) {
            var actual = workout.getWorkoutDate();
            var started = workout.getStartTime() == null ? actual.atStartOfDay(DateTimes.USER_ZONE).toInstant()
                : actual.atTime(workout.getStartTime()).atZone(DateTimes.USER_ZONE).toInstant();
            var eligible = occurrences.stream().filter(slot -> slot.knownAt(actual, started)).toList();
            var candidates = candidates(workout, eligible);
            if (candidates.isEmpty()) continue;
            if (candidates.stream().map(Occurrence::prescriptionKey).distinct().count() > 1) {
                ambiguous.add(workout.getSessionReference());
                continue;
            }
            var slot = candidates.stream().min(preference(actual)).orElseThrow();
            var execution = WorkoutTargetCompletion.evaluate(workout, slot.session().plannedTargets(), slot.session().saunaRoundsMinutes());
            var completion = execution.completion();
            if (completion == null && !performed(workout)) continue;
            matched.put(workout.getSessionReference(), new Match(slot.identity(), slot.displayName(), execution));
            if (completion != null && completion == 0) continue;
            occurrences.remove(slot);
            credited.add(new CreditedSession(slot.date(), actual, slot.position(), slot.displayName(),
                completion == null ? null : (int) Math.round(completion * 100)));
        }
        var outstanding = occurrences.stream().map(Occurrence::identity).toList();
        return new WorkoutWeekAllocation(matched, ambiguous, new ScheduleEvidence(credited, outstanding, unavailable));
    }

    private static boolean performed(Workout workout) {
        return workout.getSaunaRoundsMinutes() != null && !workout.getSaunaRoundsMinutes().isEmpty()
            || workout.getLines().stream().flatMap(line -> line.getSegments().stream()).anyMatch(segment -> !segment.isSkipped());
    }

    private static List<Occurrence> candidates(Workout workout, List<Occurrence> eligible) {
        var key = WorkoutRatingRules.snapshotKey(workout);
        if (key != null) return eligible.stream().filter(slot -> key.equals(slot.orderedKey())).toList();
        var best = new ArrayList<Occurrence>();
        int bestRank = 0;
        for (var slot : eligible) {
            int rank = manualRank(workout, slot.session());
            if (rank == 0 || rank < bestRank) continue;
            if (rank > bestRank) {
                best.clear();
                bestRank = rank;
            }
            best.add(slot);
        }
        return best;
    }

    // Exact rosters outrank plans covered with extras, then uniquely identifiable partial rosters.
    private static int manualRank(Workout workout, AssessmentPlannedSessionData plan) {
        var lines = workout.getLines();
        var targets = plan.plannedTargets();
        if (targets.isEmpty()) return lines.isEmpty() && plan.saunaSession() && workout.isSaunaSession() ? 3 : 0;
        var matching = targets.stream().filter(target -> lines.stream()
            .anyMatch(line -> WorkoutRatingRules.matches(line.getExercise(), target))).toList();
        if (matching.isEmpty()) return 0;
        if (matching.size() == targets.size() && (!plan.saunaSession() || workout.isSaunaSession())) {
            return matching.size() == lines.size() && workout.isSaunaSession() == plan.saunaSession() ? 3 : 2;
        }
        // A shared warm-up or stretch alone cannot identify a commitment to a particular training session.
        if (targets.stream().anyMatch(target -> target.exerciseType() == ExerciseType.TRAINING)
            && matching.stream().noneMatch(target -> target.exerciseType() == ExerciseType.TRAINING)) return 0;
        return 1;
    }

    private static Comparator<Occurrence> preference(LocalDate actual) {
        // Current date, nearest previous date, nearest upcoming date, then original session order.
        return Comparator.comparing((Occurrence slot) -> slot.date().isAfter(actual))
            .thenComparingLong(slot -> Math.abs(slot.date().toEpochDay() - actual.toEpochDay()))
            .thenComparingInt(Occurrence::position);
    }

    public ScheduleEvidence schedule() { return schedule; }
    Match match(Workout workout) { return matches.get(workout.getSessionReference()); }
    boolean ambiguous(Workout workout) { return ambiguous.contains(workout.getSessionReference()); }
}
