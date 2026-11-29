package com.jllado.weightcontrol.service;

import static com.jllado.weightcontrol.api.dto.CoachDtos.LoggingRelation.*;
import static org.junit.jupiter.api.Assertions.*;

import com.jllado.weightcontrol.api.dto.CoachDtos.LoggingRelation;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BackPainWorkoutSessionTest {
    @ParameterizedTest
    @CsvSource({
        "07:59:59, BEFORE",
        "08:00:00, DURING",
        "08:30:00, DURING",
        "09:00:00, DURING",
        "09:00:01, AFTER"
    })
    void usesBothRecordedBoundariesIncludingTheExactStartAndEnd(String loggedTime, LoggingRelation expected) {
        var session = new BackPainWorkoutSession(LocalDate.parse("2025-12-01"), "session", LocalTime.of(9, 0), Instant.parse("2025-12-01T09:00:00Z"));
        var evidence = session.at(Instant.parse("2025-12-01T" + loggedTime + "Z"), false);
        assertEquals(expected, evidence.relation());
        assertEquals(Instant.parse("2025-12-01T08:00:00Z"), evidence.startTime());
        assertEquals(Instant.parse("2025-12-01T09:00:00Z"), evidence.endTime());
    }

    @ParameterizedTest
    @CsvSource({
        "2025-03-30, 02:30, 2025-03-30T01:45:00Z",
        "2025-10-26, 02:30, 2025-10-26T02:45:00Z"
    })
    void missingOrRepeatedMadridClockHoursHaveNoUniqueStart(String date, String localStart, String storedEnd) {
        var end = Instant.parse(storedEnd);
        var session = new BackPainWorkoutSession(LocalDate.parse(date), "session", LocalTime.parse(localStart), end);
        var evidence = session.at(end, false);
        assertNull(evidence.startTime());
        assertEquals(end, evidence.endTime());
        assertEquals(UNKNOWN, evidence.relation());
    }

    @Test void missingAndReversedBoundariesStayUnknownAndOnlyProvenDatesAreIncluded() {
        var date = LocalDate.parse("2025-12-01");
        var loggedAt = Instant.parse("2025-12-01T08:00:00Z");
        var startOnly = new BackPainWorkoutSession(date, "start-only", LocalTime.of(9, 0), null);
        var startEvidence = startOnly.at(loggedAt.minusSeconds(1), false);
        assertNull(startEvidence.endTime());
        assertEquals(loggedAt, startEvidence.startTime());
        assertEquals(UNKNOWN, startEvidence.relation());
        assertFalse(startOnly.touchesDate(date.plusDays(1)));
        var endOnly = new BackPainWorkoutSession(date, "end-only", (LocalTime) null, loggedAt.plusSeconds(2 * 86400));
        assertNull(endOnly.at(loggedAt, false).startTime());
        assertEquals(UNKNOWN, endOnly.at(loggedAt, false).relation());
        assertFalse(endOnly.touchesDate(date.plusDays(1)));
        assertTrue(endOnly.touchesDate(date.plusDays(2)));
        var untimed = new BackPainWorkoutSession(date, "untimed", (LocalTime) null, null);
        assertEquals(UNKNOWN, untimed.at(loggedAt, false).relation());
        assertTrue(untimed.touchesDate(date));
        var reversed = new BackPainWorkoutSession(date, "reversed", LocalTime.of(9, 0), loggedAt.minusSeconds(1));
        assertEquals(UNKNOWN, reversed.at(loggedAt, false).relation());
        assertTrue(reversed.touchesDate(date));
    }
}
