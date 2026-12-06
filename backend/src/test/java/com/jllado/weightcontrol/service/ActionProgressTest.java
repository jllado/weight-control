package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ActionProgressTest {
    private final LocalDate today = LocalDate.of(2026, 10, 25);

    @Test void todayPendingPreservesYesterdayStreakButMissedPastDayResets() {
        var checks = Set.of(today.minusDays(2), today.minusDays(1));
        assertEquals(2, progress(checks, today, null).streak());
        assertEquals(0, progress(Set.of(today.minusDays(2)), today, null).streak());
        assertEquals(1, progress(checks, today.minusDays(2), null).streak());
    }

    @Test void correctedAchievementKeepsLaterChecksAndCompletionDayAllowsUndo() {
        var checks = Set.of(today.minusDays(2), today.minusDays(1), today);
        var completed = progress(checks, today, null);
        assertEquals("COMPLETED", completed.status());
        assertEquals(today, completed.completedDate());
        assertEquals(100, completed.percentage());
        assertEquals("ACTIVE", progress(Set.of(today.minusDays(2), today), today, null).status());
        assertEquals("ACTIVE", progress(checks, today.minusDays(1), null).status());
        assertEquals(1, progress(Set.of(today.minusDays(2), today), today, null).streak());
    }

    @Test void roundsProgressToNearestWholePercentAndReservesOneHundredForTheTarget() {
        var sixDays = IntStream.range(0, 6).mapToObj(today::minusDays).collect(Collectors.toSet());
        assertEquals(43, ActionProgress.calculate(today.minusDays(5), 14, sixDays, null, today, today, null, null).percentage());
        var almostTwoHundred = IntStream.range(0, 199).mapToObj(today::minusDays).collect(Collectors.toSet());
        assertEquals(99, ActionProgress.calculate(today.minusDays(198), 200, almostTwoHundred, null, today, today, null, null).percentage());
    }

    @Test void explicitStopIsNotReopenedByCorrectionsAndScheduledDaysArePending() {
        assertEquals("STOPPED", progress(Set.of(today.minusDays(2), today.minusDays(1), today), today, today).status());
        assertEquals("SCHEDULED", ActionProgress.calculate(today.plusDays(1), 3, Set.of(), null, today, today, null, null).status());
    }

    @Test void stoppedStreakRetainsItsOriginalDateRules() {
        var yesterday = today.minusDays(1);
        var firstCheck = today.minusDays(2);
        var stoppedYesterday = ActionProgress.calculate(firstCheck, 14, Set.of(firstCheck), yesterday,
            yesterday, today, yesterday, null);
        assertEquals("STOPPED", stoppedYesterday.status());
        assertEquals(0, stoppedYesterday.streak());

        var stoppedToday = ActionProgress.calculate(firstCheck, 14, Set.of(yesterday), today,
            today, today, today, today);
        assertEquals("STOPPED", stoppedToday.status());
        assertEquals(1, stoppedToday.streak());
    }

    @Test void calendarDatesSurviveMadridDstWithoutDurationArithmetic() {
        var checks = Set.of(LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 26));
        var result = ActionProgress.calculate(LocalDate.of(2026, 10, 24), 3, checks, null,
            LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 26), null, null);
        assertEquals(3, result.streak());
        assertEquals(3, result.bestStreak());
    }

    @Test void stoppingScheduledAttemptImmediatelyMovesItToHistory() {
        assertEquals("STOPPED", ActionProgress.calculate(today.plusDays(5), 14, Set.of(), today, today, today, null, null).status());
    }

    private ActionProgress progress(Set<LocalDate> checks, LocalDate date, LocalDate stopped) {
        return ActionProgress.calculate(today.minusDays(4), 3, checks, stopped, date, today, null, null);
    }
}
