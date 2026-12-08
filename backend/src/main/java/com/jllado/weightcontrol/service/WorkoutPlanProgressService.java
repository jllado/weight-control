package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutMilestoneRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutPlanProgress;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutProgressWeek;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutPlanSessionProgress;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.*;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WorkoutPlanProgressService {
    private static final int PROPOSED_WEEKS = 4;
    private final WorkoutPlanRepository plans;
    private final CoachingPlanRepository goals;
    private final WorkoutRepository workouts;
    private final UserRepository users;
    private final ObjectMapper json;
    private final WorkoutPlanSessionProgressService sessions;

    public Optional<WorkoutPlanProgress> current(User owner) {
        return plans.findByUserAndArchivedAtIsNull(owner).map(this::read);
    }

    public WorkoutPlanProgress get(User owner, Long id) {
        return read(owned(owner, id));
    }

    @Transactional
    public WorkoutPlanProgress save(User user, Long id, WorkoutMilestoneRequest request) {
        var owner = users.findByIdForUpdate(user.getId()).orElseThrow();
        var plan = owned(owner, id);
        if (plan.getArchivedAt() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The workout plan has been archived. Reload before confirming.");
        if (!request.confirmed()) throw new BadRequestException("Confirm the milestone and planned finish before saving");
        var goal = goals.findForMilestoneConfirmation(owner).orElse(null);
        var milestone = new WorkoutPlanMilestone(request.goal(), request.goalStartDate(), request.planStartDate(),
            request.plannedFinishDate(), request.targetWeeks());
        if (!milestone.appliesTo(goal, plan)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The goal or workout plan changed. Reload before confirming.");
        }
        if (request.plannedFinishDate().isBefore(request.planStartDate()) || request.plannedFinishDate().isBefore(request.goalStartDate())) {
            throw new BadRequestException("The planned finish cannot be before the goal or workout plan starts");
        }
        plan.setMilestone(milestone);
        var today = LocalDate.now(DateTimes.USER_ZONE);
        return calculate(plan, goal.getGoal(), goal.getStartDate(), milestone, today, sessions.calculate(plan, today));
    }

    /** Called with the owner's plan write lock, before the archive transaction commits. */
    @Transactional
    public void archive(WorkoutPlan plan, Instant archivedAt) {
        var finish = archivedAt.atZone(DateTimes.USER_ZONE).toLocalDate();
        // The last explicit confirmation owns this workout period even if the live coaching goal changed.
        var milestone = plan.getMilestone();
        var sessionProgress = sessions.calculate(plan, finish);
        plan.setArchivedAt(archivedAt);
        WorkoutPlanProgress snapshot;
        if (milestone != null && plan.getStartDate().equals(milestone.getPlanStartDate())) {
            snapshot = calculate(plan, milestone.getGoal(), milestone.getGoalStartDate(), milestone, finish, sessionProgress);
        } else {
            var goal = goals.findByUser(plan.getUser()).filter(g -> !g.getStartDate().isAfter(finish)).orElse(null);
            snapshot = calculate(plan, goal == null ? null : goal.getGoal(), goal == null ? null : goal.getStartDate(), null, finish, sessionProgress);
        }
        try {
            plan.setArchivedProgressJson(json.writeValueAsString(snapshot));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot archive workout plan progress", e);
        }
    }

    private WorkoutPlan owned(User owner, Long id) {
        return plans.findByIdAndUser(id, owner).orElseThrow(() -> new NotFoundException("Workout plan not found"));
    }

    private WorkoutPlanProgress read(WorkoutPlan plan) {
        if (plan.getArchivedProgressJson() != null) {
            try {
                return json.readValue(plan.getArchivedProgressJson(), WorkoutPlanProgress.class);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Cannot read archived workout plan progress", e);
            }
        }
        // Earlier archives have no saved goal association or confirmed milestone.
        var goal = plan.getArchivedAt() == null ? goals.findByUser(plan.getUser()).orElse(null) : null;
        var milestone = plan.getMilestone();
        if (milestone != null && !milestone.appliesTo(goal, plan)) milestone = null;
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var sessionProgress = plan.getArchivedAt() == null ? sessions.calculate(plan, today) : null;
        return calculate(plan, goal == null ? null : goal.getGoal(), goal == null ? null : goal.getStartDate(),
            milestone, today, sessionProgress);
    }

    private WorkoutPlanProgress calculate(WorkoutPlan plan, String goal, LocalDate goalStart, WorkoutPlanMilestone milestone, LocalDate today, WorkoutPlanSessionProgress sessionProgress) {
        boolean confirmed = milestone != null;
        var plannedFinish = confirmed ? milestone.getPlannedFinishDate() : null;
        int target = confirmed ? milestone.getTargetWeeks() : PROPOSED_WEEKS;
        var actualFinish = plan.getArchivedAt() == null ? null : plan.getArchivedAt().atZone(DateTimes.USER_ZONE).toLocalDate();
        var planStart = plan.getStartDate();
        var trackingStart = goalStart != null && goalStart.isAfter(planStart) ? goalStart : planStart;
        var through = actualFinish == null ? today : actualFinish;
        if (plannedFinish != null && plannedFinish.isBefore(through)) through = plannedFinish;
        long elapsed = Math.max(0, ChronoUnit.DAYS.between(planStart, through) + 1);
        Long total = plannedFinish == null ? null : ChronoUnit.DAYS.between(planStart, plannedFinish) + 1;
        var weeks = confirmed && !trackingStart.isAfter(through) ? weeks(plan, trackingStart, through) : List.<WorkoutProgressWeek>of();
        int count = 0, streak = 0, best = 0;
        LocalDate achieved = null;
        for (var week : weeks) {
            if (week.qualifies()) {
                count++;
                streak++;
                best = Math.max(best, streak);
                if (streak == target && achieved == null) achieved = week.qualifyingDate();
            } else if (actualFinish != null || plannedFinish.isBefore(today) || week.endDate().isBefore(today)) {
                streak = 0;
            }
        }
        return new WorkoutPlanProgress(plan.getId(), plan.getStartDate(), plan.getReviewDate(), plannedFinish, actualFinish,
            goal, goalStart, confirmed, target,
            trackingStart, through, elapsed, total, count, streak, best, achieved, weeks, sessionProgress);
    }

    private List<WorkoutProgressWeek> weeks(WorkoutPlan plan, LocalDate from, LocalDate through) {
        var versions = new ArrayList<>(plan.getPreviousVersions());
        versions.add(plan.currentVersion());
        var schedules = versions.stream().map(ProgressSchedule::new).toList();
        var workoutDates = new TreeSet<LocalDate>();
        var trainingDates = new TreeSet<LocalDate>();
        for (var workout : workouts.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(plan.getUser(), from, through)) {
            workoutDates.add(workout.getWorkoutDate());
            String key = WorkoutRatingRules.snapshotKey(workout);
            if (key != null && scheduled(plan, schedules, workout, key)) trainingDates.add(workout.getWorkoutDate());
        }
        var result = new ArrayList<WorkoutProgressWeek>();
        for (var first = from; !first.isAfter(through); ) {
            var period = PlanningWeekService.period(plan.getUser(), first);
            var last = period.end().isAfter(through) ? through : period.end();
            var dates = List.copyOf(trainingDates.subSet(first, true, last, true));
            LocalDate qualifying = dates.stream().skip(1).filter(d -> d.isAfter(dates.getFirst().plusDays(1))).findFirst().orElse(null);
            boolean partial = period.transition() || !first.equals(period.start()) || !last.equals(period.end());
            result.add(new WorkoutProgressWeek(period.start(), period.end(), first, last, partial,
                List.copyOf(workoutDates.subSet(first, true, last, true)), dates, qualifying, qualifying != null));
            first = last.plusDays(1);
        }
        return result;
    }

    /** Index the same saved prescription keys that weekly workout allocation uses. */
    private record ProgressSchedule(WorkoutPlanVersion version, Map<String, Set<Long>> strengthTargets) {
        ProgressSchedule(WorkoutPlanVersion version) {
            this(version, new HashMap<>());
            for (var day : version.getDays()) {
                for (var session : day.sessions()) {
                    var targets = session.lines().stream().map(WorkoutPlanSessionEvidence::snapshot).toList();
                    String key = WorkoutPlanSessionEvidence.orderedKey(session.name(), targets, session.saunaRoundsMinutes());
                    var ids = strengthTargets.computeIfAbsent(key, unused -> new HashSet<>());
                    targets.stream().filter(t -> t.exerciseType() == ExerciseType.TRAINING && t.trackingMode() != ExerciseTrackingMode.CARDIO)
                        .map(WorkoutPlanTargetSnapshot::exerciseId).forEach(ids::add);
                }
            }
        }

        boolean includes(Workout workout, String key) {
            var ids = strengthTargets.get(key);
            if (ids == null || version.getStartDate().isAfter(workout.getWorkoutDate())) return false;
            return workout.getLines().stream().anyMatch(line -> ids.contains(line.getExercise().getId())
                && line.getSegments().stream().anyMatch(set -> !set.isSkipped()));
        }
    }

    private boolean scheduled(WorkoutPlan plan, List<ProgressSchedule> schedules, Workout workout, String key) {
        var date = workout.getWorkoutDate();
        var dayStart = date.atStartOfDay(DateTimes.USER_ZONE);
        var time = workout.getStartTime();
        Instant start = time == null ? dayStart.toInstant() : date.atTime(time).atZone(DateTimes.USER_ZONE).toInstant();
        Instant end = start;
        if (time == null) {
            // The workout had already happened when saved. On an archive day a prior log can prove that bound.
            end = dayStart.plusDays(1).toInstant().minusNanos(1);
            if (workout.getCreatedAt().isBefore(end)) end = workout.getCreatedAt();
        }
        if (start.isBefore(plan.getCreatedAt()) || plan.getArchivedAt() != null && !end.isBefore(plan.getArchivedAt())) return false;
        ProgressSchedule schedule = null;
        for (var next : schedules) {
            if (next.version().getUpdatedAt().isAfter(end)) break;
            if (next.version().getUpdatedAt().isAfter(start) && (schedule == null || !schedule.includes(workout, key))) return false;
            schedule = next;
        }
        return schedule != null && schedule.includes(workout, key);
    }
}
