package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentPlannedSessionData;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutPlanSessionProgress;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutPlan;
import com.jllado.weightcontrol.repository.ExerciseRepository;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class WorkoutPlanSessionProgressService {
    private final WorkoutRepository workouts;
    private final ExerciseRepository exercises;

    WorkoutPlanSessionProgress calculate(WorkoutPlan plan, LocalDate today) {
        var owner = plan.getUser();
        var start = plan.getStartDate();
        var review = plan.getReviewDate();
        var through = today.isBefore(review) ? today : review;
        var recorded = workouts.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(owner, start, through).stream()
            .collect(Collectors.groupingBy(workout -> PlanningWeekService.period(owner, workout.getWorkoutDate()).start()));
        var walkingIds = exercises.findWalkingExerciseIds();
        int logged = 0, planned = 0;
        boolean walksOnly = true;
        for (var first = start; !first.isAfter(review); ) {
            var period = PlanningWeekService.period(owner, first);
            var last = review.isBefore(period.end()) ? review : period.end();
            var days = WeeklyWorkoutTargetService.days(new PlanningWeekService.Period(first, last), List.of(plan));
            for (var day : days) {
                var sessions = plannedSessions(plan, day);
                if (sessions == null) return null;
                planned += sessions.size();
                walksOnly &= sessions.stream().allMatch(session -> isWalk(session, walkingIds));
            }
            List<Workout> periodWorkouts = recorded.get(period.start());
            if (periodWorkouts != null) logged += WorkoutWeekAllocation.allocate(days, periodWorkouts).schedule().credited().size();
            first = last.plusDays(1);
        }
        return planned == 0 ? null : new WorkoutPlanSessionProgress(logged, planned, walksOnly);
    }

    private List<AssessmentPlannedSessionData> plannedSessions(WorkoutPlan plan, WeeklyWorkoutTargets.Day day) {
        if (day.evidence().day() != null) return day.evidence().day().sessions();
        // A newly saved schedule can explicitly start before it was entered. Its slots are planned,
        // but the weekly allocator still requires dated evidence before crediting a recording.
        var first = plan.getPreviousVersions().isEmpty() ? plan.currentVersion() : plan.getPreviousVersions().getFirst();
        var created = plan.getCreatedAt().atZone(DateTimes.USER_ZONE).toLocalDate();
        if (day.date().isAfter(created) || !first.getUpdatedAt().atZone(DateTimes.USER_ZONE).toLocalDate().equals(created)) return null;
        var scheduled = first.dayOn(day.date());
        return scheduled == null ? List.of() : WorkoutPlanEvidenceResolver.sessions(scheduled);
    }

    private boolean isWalk(AssessmentPlannedSessionData session, Set<Long> walkingIds) {
        return !session.saunaSession() && !session.plannedTargets().isEmpty() && session.plannedTargets().stream()
            .allMatch(target -> target.trackingMode() == ExerciseTrackingMode.CARDIO && walkingIds.contains(target.exerciseId()));
    }
}
