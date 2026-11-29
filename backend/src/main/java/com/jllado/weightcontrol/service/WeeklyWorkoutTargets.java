package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentWeeklyPlanData;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record WeeklyWorkoutTargets(Period current, Period previous, Period yearAgo, WorkoutWeekAllocation.ScheduleEvidence schedule) {
    public WeeklyWorkoutTargets(Period current, Period previous, Period yearAgo) {
        this(current, previous, yearAgo, null);
    }

    public record Day(LocalDate date, AssessmentWeeklyPlanData evidence, @JsonIgnore List<Instant> knownSince) {
        public Day(LocalDate date, AssessmentWeeklyPlanData evidence) { this(date, evidence, null); }

        Instant occurrenceKnownSince(int index) { return knownSince == null ? evidence.updatedAt() : knownSince.get(index); }
    }
    public record Period(List<Day> days, Integer totalSessions, Integer strengthSessions, Integer cardioSessions,
        Integer stretchingSessions, Integer saunaSessions, Integer activeCardioSeconds) { }
}
