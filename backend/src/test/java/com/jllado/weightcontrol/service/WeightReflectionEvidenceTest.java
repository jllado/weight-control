package com.jllado.weightcontrol.service;

import static com.jllado.weightcontrol.service.WeightReflectionEvidence.Code.*;
import static com.jllado.weightcontrol.domain.RoutineAutomaticTrigger.WEIGHT_MEASUREMENT;
import static com.jllado.weightcontrol.domain.RoutineCadence.WEEKLY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.domain.PlanningWeekChange;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Weight;
import com.jllado.weightcontrol.repository.RoutineRepository;
import com.jllado.weightcontrol.repository.WeightRepository;
import com.jllado.weightcontrol.service.WeightReflectionEvidence.Assessment;
import com.jllado.weightcontrol.service.WeightReflectionEvidence.Code;
import com.jllado.weightcontrol.service.WeightReflectionEvidence.Reason;
import com.jllado.weightcontrol.util.DateTimes;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WeightReflectionEvidenceTest {
    private final WeightRepository weights = mock(WeightRepository.class);
    private final RoutineRepository routines = mock(RoutineRepository.class);
    private final WeightReflectionEvidence service = new WeightReflectionEvidence(weights, routines);
    private final User user = new User();

    @BeforeEach
    void initializeSchedule() {
        scheduleFrom("2020-01-01");
    }

    private void scheduleFrom(String startDate) {
        var routine = new Routine();
        routine.setStartDate(DateTimes.startOfDay(LocalDate.parse(startDate)));
        when(routines.findFirstByUserAndCadenceAndAutomaticTriggerOrderByStartDateAsc(user, WEEKLY, WEIGHT_MEASUREMENT)).thenReturn(Optional.of(routine));
    }

    @Test
    void countsOneLatestReadingPerScheduledBucketAndQualifiesAtExactlySeventy() {
        user.setCreatedAt(Instant.parse("2026-11-01T12:00:00Z"));
        var first = weight("2026-11-07T09:00Z", "70");
        var second = weight("2026-11-14T09:00Z", "70");
        var repeats = assess("2026-11-13", first, weight("2026-11-13T08:00Z", "70.4"));
        assertThat(repeats.consecutiveHighWeeks()).isEqualTo(1);
        assertThat(repeats.reasons()).isEmpty();

        var result = assess("2026-11-14", first, second);
        assertThat(result.ready()).isTrue();
        assertThat(result.consecutiveHighWeeks()).isEqualTo(2);
        assertThat(reason(result, HIGH_WEIGHT).onsetDate()).isEqualTo("2026-11-14");
        assertThat(reason(result, HIGH_WEIGHT).evidence()).contains("70 kg on 2026-11-07", "70 kg on 2026-11-14");
        assertThat(assess("2026-11-14", first, second, weight("2026-11-14T18:00Z", "69.99")).reasons()).isEmpty();
    }

    @Test
    void emptyCurrentBucketIsPendingButAMissedCompletedWeekBreaksTheHighPair() {
        user.setCreatedAt(Instant.parse("2026-11-07T10:00:00Z"));
        var first = weight("2026-11-07T09:00Z", "70.1");
        var second = weight("2026-11-14T09:00Z", "70");
        var pending = assess("2026-11-27", first, second);
        assertThat(pending.consecutiveHighWeeks()).isEqualTo(2);
        assertThat(reason(pending, HIGH_WEIGHT).onsetDate()).isEqualTo("2026-11-14");
        assertThat(pending.missedWeeks()).isZero();

        var closed = assess("2026-11-28", first, second);
        assertThat(closed.consecutiveHighWeeks()).isZero();
        assertThat(closed.missedWeeks()).isOne();
        assertThat(closed.reasons()).isEmpty();
        var restarting = assess("2026-11-28", first, second, weight("2026-11-28T12:00Z", "71"));
        assertThat(restarting.consecutiveHighWeeks()).isOne();
        assertThat(restarting.reasons()).isEmpty();
    }

    @Test
    void consecutiveDatedPlanningPeriodsUseMadridDatesAcrossBothClockAndWeekStartChanges() {
        user.setCreatedAt(Instant.parse("2026-03-26T10:00:00Z"));
        user.getPlanningWeekChanges().add(new PlanningWeekChange(user, LocalDate.parse("2026-03-30")));
        var sunday = weight("2026-03-29T21:58Z", "70");
        var monday = weight("2026-03-29T22:01Z", "72");
        var result = assess("2026-03-30", sunday, monday);
        assertThat(result.lastDate()).isEqualTo("2026-03-30");
        assertThat(result.daysSinceLast()).isZero();
        assertThat(result.missedWeeks()).isZero();
        assertThat(reason(result, HIGH_WEIGHT).onsetDate()).isEqualTo("2026-03-30");
        user.setWeightReminderDay(DayOfWeek.WEDNESDAY);
        assertThat(assess("2026-03-30", sunday, monday)).isEqualTo(result);
    }

    @Test
    void shortenedTransitionBecomesAMissedOpportunityOnlyAtItsActualEndAndRollsOutByPeriodCount() {
        user.setCreatedAt(Instant.parse("2026-10-31T10:00:00Z"));
        user.getPlanningWeekChanges().add(new PlanningWeekChange(user, LocalDate.parse("2026-11-23")));
        var october31 = weight("2026-10-31T08:00Z", "69");
        var november14 = weight("2026-11-14T08:00Z", "69");
        assertThat(assess("2026-11-22", october31, november14).missedWeeks()).isOne();
        var monday = assess("2026-11-23", october31, november14);
        assertThat(reason(monday, MISSED_WEEKS).onsetDate()).isEqualTo("2026-11-23");
        assertThat(reason(monday, MISSED_WEEKS).evidence()).contains("2 of the last 4", "2026-11-07 to 2026-11-13", "2026-11-21 to 2026-11-22");
        var december7 = assess("2026-12-07", october31, november14, weight("2026-11-23T09:00Z", "68"), weight("2026-11-30T09:00Z", "68"));
        assertThat(december7.missedWeeks()).isOne();
        assertThat(december7.reasons()).isEmpty();
    }

    @Test
    void elapsingFifteenMadridCalendarDaysQualifiesDespiteTheClockChange() {
        user.setCreatedAt(Instant.parse("2026-10-18T22:00:00Z"));
        var last = weight("2026-10-19T23:45+02:00", "69.81");
        var day14 = assess("2026-11-02", last);
        assertThat(day14.daysSinceLast()).isEqualTo(14);
        assertThat(day14.reasons()).isEmpty();

        var day15 = assess("2026-11-03", last);
        assertThat(day15.daysSinceLast()).isEqualTo(15);
        assertThat(day15.lastKg()).isEqualByComparingTo("69.81");
        assertThat(day15.lastDate()).isEqualTo("2026-10-19");
        assertThat(reason(day15, OVERDUE_WEIGH_IN).onsetDate()).isEqualTo("2026-11-03");
        var recent = assess("2026-11-04", last, weight("2026-11-04T09:00Z", "69.90"));
        assertThat(recent.reasons()).isEmpty();
        assertThat(recent.daysSinceLast()).isZero();
    }

    @Test
    void missedWeeksUseOnlyTheLastFourCompletedScheduledWeeksAndCanOverlapTheOverdueReason() {
        user.setCreatedAt(Instant.parse("2026-10-01T08:00:00Z"));
        var october24 = weight("2026-10-24T10:00Z", "68.50");
        var november7 = weight("2026-11-07T10:00Z", "69");
        var result = assess("2026-11-22", october24, november7);
        assertThat(result.missedWeeks()).isEqualTo(2);
        assertThat(result.reasons()).extracting(Reason::code).containsExactly(OVERDUE_WEIGH_IN, MISSED_WEEKS);
        assertThat(reason(result, MISSED_WEEKS).evidence()).contains("2 of the last 4", "2026-10-31 to 2026-11-06", "2026-11-14 to 2026-11-20")
            .doesNotContain("2026-10-17", "2026-11-21");
        assertThat(reason(result, OVERDUE_WEIGH_IN).evidence()).isEqualTo("15 days since the last weigh-in on 2026-11-07.");

        var recent = assess("2026-11-23", october24, november7, weight("2026-11-23T08:00Z", "69.2"));
        assertThat(recent.reasons()).extracting(Reason::code).containsExactly(MISSED_WEEKS);
        assertThat(recent.lastDate()).isEqualTo("2026-11-23");
    }

    @Test
    void highAndMissedWeeksCanCoexistAndFurtherHighsPreserveTheOriginalOnset() {
        user.setCreatedAt(Instant.parse("2026-10-24T10:00:00Z"));
        var first = weight("2026-11-07T08:00Z", "70.23");
        var second = weight("2026-11-14T08:00Z", "70.1");
        var later = weight("2026-11-18T18:00Z", "70.25");
        var result = assess("2026-11-21", first, second, later);
        assertThat(result.reasons()).extracting(Reason::code).containsExactly(HIGH_WEIGHT, MISSED_WEEKS);
        assertThat(result.onsetDate()).isEqualTo("2026-11-07");
        assertThat(reason(result, HIGH_WEIGHT).onsetDate()).isEqualTo("2026-11-14");
        assertThat(reason(result, HIGH_WEIGHT).evidence()).contains("70.25 kg on 2026-11-18");

        var dip = weight("2026-11-21T08:00Z", "68.5");
        var newHigh = weight("2026-11-23T08:00Z", "71.25");
        var returned = assess("2026-11-23", first, second, later, dip, newHigh);
        assertThat(returned.consecutiveHighWeeks()).isEqualTo(3);
        assertThat(reason(returned, HIGH_WEIGHT).onsetDate()).isEqualTo("2026-11-23");
    }

    @Test
    void neverWeighedUsesFullWeeksSinceMadridRegistrationWithoutInventingALastDateOrValue() {
        user.setCreatedAt(Instant.parse("2026-10-30T23:10:00Z")); // Saturday, October 31 in Madrid
        var before = assess("2026-10-30");
        assertThat(before.ready()).isFalse();
        assertThat(before.missedWeeks()).isZero();
        var oneWeek = assess("2026-11-13");
        assertThat(oneWeek.ready()).isFalse();
        assertThat(oneWeek.reasons()).isEmpty();
        assertThat(oneWeek.missedWeeks()).isOne();
        var twoWeeks = assess("2026-11-14");
        assertThat(twoWeeks.ready()).isTrue();
        assertThat(twoWeeks.reasons()).extracting(Reason::code).containsExactly(MISSED_WEEKS);
        assertThat(twoWeeks.missedWeeks()).isEqualTo(2);
        assertThat(twoWeeks.onsetDate()).isEqualTo("2026-11-14");
        assertThat(twoWeeks.lastKg()).isNull();
        assertThat(twoWeeks.lastDate()).isNull();
        assertThat(twoWeeks.daysSinceLast()).isNull();
        assertThat(reason(twoWeeks, MISSED_WEEKS).evidence()).contains("2 of the last 2");
        assertThat(assess("2027-01-01").onsetDate()).isEqualTo("2026-11-14");
    }

    @Test
    void importPredatingRegistrationCanQualifyAndThePartialInitialWeekCannotBeMissed() {
        user.setCreatedAt(Instant.parse("2026-11-18T12:00:00Z"));
        assertThat(assess("2026-11-28").missedWeeks()).isOne();
        var imported = assess("2026-11-07", weight("2026-11-04T09:00Z", "70"), weight("2026-11-07T09:00Z", "71"));
        assertThat(imported.reasons()).extracting(Reason::code).containsExactly(HIGH_WEIGHT);
        assertThat(imported.onsetDate()).isEqualTo("2026-11-07");
    }

    @Test
    void lateScheduleDoesNotInventMissedWeeksButActualImportsCanDocumentEarlierTracking() {
        user.setCreatedAt(Instant.parse("2020-01-01T09:00:00Z"));
        scheduleFrom("2026-11-14");
        assertThat(assess("2026-11-20").missedWeeks()).isZero();
        assertThat(assess("2026-11-27").missedWeeks()).isOne();
        var eligible = assess("2026-11-28");
        assertThat(eligible.missedWeeks()).isEqualTo(2);
        assertThat(eligible.onsetDate()).isEqualTo("2026-11-28");

        var imported = assess("2026-11-21", weight("2026-11-03T09:00Z", "69"));
        assertThat(imported.missedWeeks()).isEqualTo(2);
        assertThat(imported.reasons()).extracting(Reason::code).containsExactly(OVERDUE_WEIGH_IN, MISSED_WEEKS);
        assertThat(reason(imported, MISSED_WEEKS).evidence()).contains("2026-11-07 to 2026-11-13", "2026-11-14 to 2026-11-20");
    }

    @Test
    void absentRoutineSupportsRealWeightAndGapEvidenceWithoutInventingScheduledMisses() {
        user.setCreatedAt(Instant.parse("2026-10-01T08:00:00Z"));
        when(routines.findFirstByUserAndCadenceAndAutomaticTriggerOrderByStartDateAsc(user, WEEKLY, WEIGHT_MEASUREMENT)).thenReturn(Optional.empty());
        assertThat(assess("2026-11-22").ready()).isFalse();
        var first = weight("2026-11-07T09:00Z", "70");
        var second = weight("2026-11-14T09:00Z", "70.1");
        assertThat(assess("2026-11-14", first, second).reasons()).extracting(Reason::code).containsExactly(HIGH_WEIGHT);
        var stale = assess("2026-12-07", first, second);
        assertThat(stale.reasons()).extracting(Reason::code).containsExactly(OVERDUE_WEIGH_IN);
        assertThat(stale.missedWeeks()).isZero();
    }

    private Assessment assess(String date, Weight... rows) {
        var asOf = LocalDate.parse(date);
        when(weights.findByUserAndMeasuredAtLessThanOrderByMeasuredAtAscIdAsc(user, DateTimes.startOfDay(asOf.plusDays(1)))).thenReturn(List.of(rows));
        return service.assess(user, asOf);
    }

    private Reason reason(Assessment assessment, Code code) {
        return assessment.reasons().stream().filter(item -> item.code() == code).findFirst().orElseThrow();
    }

    private Weight weight(String time, String kg) {
        var result = new Weight();
        result.setMeasuredAt(OffsetDateTime.parse(time));
        result.setWeight(new BigDecimal(kg));
        return result;
    }
}
