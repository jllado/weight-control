package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.CoachDtos.BackPainWorkoutTiming;
import com.jllado.weightcontrol.api.dto.CoachDtos.LoggingRelation;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** Only the recorded boundaries of an owned workout are used to contextualize a check-in. */
public record BackPainWorkoutSession(LocalDate workoutDate, String sessionReference, Instant start, Instant end) {
    public BackPainWorkoutSession(LocalDate workoutDate, String sessionReference, LocalTime localStart, Instant end) {
        this(workoutDate, sessionReference, startInstant(workoutDate, localStart), end);
    }

    private static Instant startInstant(LocalDate date, LocalTime time) {
        if (time == null) return null;
        var local = date.atTime(time);
        var offsets = DateTimes.USER_ZONE.getRules().getValidOffsets(local);
        return offsets.size() == 1 ? local.toInstant(offsets.getFirst()) : null;
    }

    boolean touchesDate(LocalDate date) {
        if (workoutDate.equals(date)) return true;
        if (workoutDate.isAfter(date) || end == null) return false;
        var endDate = end.atZone(DateTimes.USER_ZONE).toLocalDate();
        // With only an end, that date has a recorded boundary but intervening dates have no established interval.
        return start == null ? date.equals(endDate) : !date.isAfter(endDate);
    }

    BackPainWorkoutTiming at(Instant loggedAt, boolean backdated) {
        var relation = LoggingRelation.UNKNOWN;
        if (!backdated && start != null && end != null && !end.isBefore(start)) {
            if (loggedAt.isBefore(start)) relation = LoggingRelation.BEFORE;
            else if (loggedAt.isAfter(end)) relation = LoggingRelation.AFTER;
            else relation = LoggingRelation.DURING;
        }
        return new BackPainWorkoutTiming(sessionReference, start, end, relation);
    }
}
