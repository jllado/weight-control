package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentPlannedSessionData;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.WorkoutPlanRepository;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

@Service
public class WeeklyWorkoutTargetService {
    private final WorkoutPlanRepository plans;
    public WeeklyWorkoutTargetService(WorkoutPlanRepository plans) { this.plans = plans; }
    public WeeklyWorkoutTargets capture(User user, LocalDate periodEnd, List<Workout> workouts) {
        var periods = WeeklyMetricsCalculator.comparisonPeriods(user, periodEnd);
        var current = period(user, periods.current());
        var schedule = WorkoutWeekAllocation.allocate(current.days(), workouts).schedule();
        return new WeeklyWorkoutTargets(current, period(user, periods.previous()), period(user, periods.yearAgo()), schedule);
    }
    private WeeklyWorkoutTargets.Period period(User user, PlanningWeekService.Period window) {
        var candidates = plans.findAssessmentCandidates(user, window.end(), window.start().atStartOfDay(DateTimes.USER_ZONE).toInstant(),
            window.end().plusDays(1).atStartOfDay(DateTimes.USER_ZONE).toInstant());
        return summarize(days(window, candidates));
    }
    static List<WeeklyWorkoutTargets.Day> days(PlanningWeekService.Period window, List<WorkoutPlan> candidates) {
        return window.start().datesUntil(window.end().plusDays(1))
            .map(date -> WorkoutPlanEvidenceResolver.resolveDay(date, candidates)).toList();
    }
    static WeeklyWorkoutTargets.Period summarize(List<WeeklyWorkoutTargets.Day> days) {
        if (days.stream().anyMatch(day -> !day.evidence().evidenceStatus().equals("AVAILABLE")))
            return new WeeklyWorkoutTargets.Period(days, null, null, null, null, null, null);
        var sessions = days.stream().flatMap(day -> day.evidence().day().sessions().stream()).toList();
        var cardio = sessions.stream().flatMap(session -> session.plannedTargets().stream()).filter(WeeklyWorkoutTargetService::cardio).toList();
        var segments = cardio.stream().flatMap(target -> target.segments().stream()).toList();
        Integer seconds = segments.stream().anyMatch(segment -> segment.durationSeconds() == null) ? null
            : segments.stream().mapToInt(WorkoutPlanDay.Segment::durationSeconds).sum();
        return new WeeklyWorkoutTargets.Period(days, sessions.size(), count(sessions, target -> target.exerciseType() == ExerciseType.TRAINING && target.trackingMode() != ExerciseTrackingMode.CARDIO),
            count(sessions, WeeklyWorkoutTargetService::cardio), count(sessions, target -> target.exerciseType() == ExerciseType.STRETCHING),
            (int) sessions.stream().filter(AssessmentPlannedSessionData::saunaSession).count(), seconds);
    }
    private static boolean cardio(WorkoutPlanTargetSnapshot target) {
        return target.exerciseType() == ExerciseType.TRAINING && target.trackingMode() == ExerciseTrackingMode.CARDIO;
    }
    private static int count(List<AssessmentPlannedSessionData> sessions, Predicate<WorkoutPlanTargetSnapshot> predicate) {
        return (int) sessions.stream().filter(session -> session.plannedTargets().stream().anyMatch(predicate)).count();
    }
}
