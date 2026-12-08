package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.*;
import com.jllado.weightcontrol.domain.WorkoutPlan;
import com.jllado.weightcontrol.domain.WorkoutPlanDay;
import com.jllado.weightcontrol.domain.WorkoutPlanSessionEvidence;
import com.jllado.weightcontrol.domain.WorkoutPlanVersion;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/** The same dated, conservative plan evidence used by assessments and frozen weekly reports. */
public final class WorkoutPlanEvidenceResolver {
    private static final AssessmentWeeklyPlanData UNAVAILABLE = new AssessmentWeeklyPlanData("UNAVAILABLE", null, null, null, null);

    private WorkoutPlanEvidenceResolver() { }
    public static AssessmentWeeklyPlanData resolve(LocalDate date, List<WorkoutPlan> plans) {
        return resolveDay(date, plans).evidence();
    }

    static WeeklyWorkoutTargets.Day resolveDay(LocalDate date, List<WorkoutPlan> plans) {
        var dayStart = date.atStartOfDay(DateTimes.USER_ZONE).toInstant();
        var dayEnd = date.plusDays(1).atStartOfDay(DateTimes.USER_ZONE).toInstant();
        var candidates = plans.stream().filter(plan -> plan.getCreatedAt().isBefore(dayEnd)
                && (plan.getArchivedAt() == null || plan.getArchivedAt().isAfter(dayStart)))
            .map(plan -> evidence(date, dayStart, dayEnd, plan))
            .filter(result -> !result.evidence().evidenceStatus().equals("UNAVAILABLE")).toList();
        if (candidates.isEmpty()) return new WeeklyWorkoutTargets.Day(date, UNAVAILABLE);
        if (candidates.size() > 1) return new WeeklyWorkoutTargets.Day(date, new AssessmentWeeklyPlanData("AMBIGUOUS", null, null, null, null));
        return candidates.getFirst();
    }

    private static WeeklyWorkoutTargets.Day evidence(LocalDate date, Instant dayStart, Instant dayEnd, WorkoutPlan plan) {
        var versions = new ArrayList<>(plan.getPreviousVersions());
        versions.add(plan.currentVersion());
        if (versions.stream().allMatch(version -> version.getStartDate().isAfter(date))) return new WeeklyWorkoutTargets.Day(date, UNAVAILABLE);
        var first = versions.getFirst();
        if (!first.getUpdatedAt().isBefore(dayEnd)) return missing(date, "HISTORICAL_VERSION_UNAVAILABLE", first);
        if (first.getUpdatedAt().isAfter(dayStart)) return missing(date, "AMBIGUOUS", first);

        int index = 0;
        while (index + 1 < versions.size() && !versions.get(index + 1).getUpdatedAt().isAfter(dayStart)) index++;
        var version = versions.get(index);
        var day = version.dayOn(date);
        for (int i = index + 1; i < versions.size(); i++) {
            var next = versions.get(i);
            if (!next.getUpdatedAt().isBefore(dayEnd)) break;
            if (!Objects.equals(day, next.dayOn(date))) return missing(date, "AMBIGUOUS", version);
        }
        if (day == null) return new WeeklyWorkoutTargets.Day(date, UNAVAILABLE);
        if (plan.getArchivedAt() != null && plan.getArchivedAt().isBefore(dayEnd)) return missing(date, "AMBIGUOUS", version);
        var sessions = sessions(day);
        var evidence = new AssessmentWeeklyPlanData("AVAILABLE", version.getStartDate(), version.getReviewDate(), version.getUpdatedAt(),
            new AssessmentPlannedDayData(day.day(), day.rest(), day.note(), sessions));
        return new WeeklyWorkoutTargets.Day(date, evidence, knownSince(date, versions.subList(0, index + 1)));
    }

    static List<AssessmentPlannedSessionData> sessions(WorkoutPlanDay day) {
        return day.sessions().stream().map(WorkoutPlanEvidenceResolver::sessionEvidence).toList();
    }

    private static AssessmentPlannedSessionData sessionEvidence(WorkoutPlanDay.Session session) {
        var targets = session.lines().stream().map(WorkoutPlanSessionEvidence::snapshot).toList();
        return new AssessmentPlannedSessionData(session.name(), session.note(), WorkoutPlanSessionEvidence.key(session.name(), targets, session.saunaRoundsMinutes()),
            targets, session.saunaSession(), session.saunaRoundsMinutes());
    }

    /** Carry only occurrences continuously present across versions. Added duplicates start their own history. */
    private static List<Instant> knownSince(LocalDate date, List<WorkoutPlanVersion> versions) {
        var previous = new HashMap<String, ArrayDeque<Instant>>();
        var origins = new ArrayList<Instant>();
        for (var version : versions) {
            var next = new HashMap<String, ArrayDeque<Instant>>();
            origins.clear();
            var day = version.dayOn(date);
            if (day != null) {
                for (var session : day.sessions()) {
                    var targets = session.lines().stream().map(WorkoutPlanSessionEvidence::snapshot).toList();
                    var key = WorkoutPlanSessionEvidence.prescriptionKey(session.name(), targets, session.saunaRoundsMinutes());
                    var remaining = previous.get(key);
                    var since = remaining == null || remaining.isEmpty() ? version.getUpdatedAt() : remaining.removeFirst();
                    origins.add(since);
                    next.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(since);
                }
            }
            previous = next;
        }
        return List.copyOf(origins);
    }

    private static WeeklyWorkoutTargets.Day missing(LocalDate date, String status, WorkoutPlanVersion version) {
        return new WeeklyWorkoutTargets.Day(date, new AssessmentWeeklyPlanData(status, version.getStartDate(), version.getReviewDate(), version.getUpdatedAt(), null));
    }
}
