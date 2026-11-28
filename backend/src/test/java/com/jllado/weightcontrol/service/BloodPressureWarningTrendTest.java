package com.jllado.weightcontrol.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.util.DateTimes;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BloodPressureWarningTrendTest {
    private final User user = new User();
    private final BloodPressureRepository pressures = mock(BloodPressureRepository.class);
    private final BloodPressureWarningTrend trend = new BloodPressureWarningTrend(pressures);

    @Test
    void averagesAllCurrentReadingsWithAClampedLocalMonthCutoffAndAnArbitrarilyOldBaseline() {
        var asOf = LocalDate.parse("2026-03-31");
        records(asOf,
            reading("2021-01-05T10:00+01:00", 138, 94),
            reading("2026-02-28T01:59+01:00", 160, 100),
            reading("2026-02-28T02:00+01:00", 120, 79),
            reading("2026-03-31T14:00+02:00", 121, 80),
            reading("2026-03-31T23:59+02:00", 120, 80));
        var current = trend.evidence(user, asOf).orElseThrow().current();
        assertThat(current.systolic()).isEqualByComparingTo("120.33");
        assertThat(current.diastolic()).isEqualByComparingTo("79.67");
        assertThat(current.stage()).isEqualTo("ELEVATED");
        assertThat(current.firstReadingDate()).isEqualTo("2026-02-28");
        assertThat(current.lastReadingDate()).isEqualTo("2026-03-31");
    }

    @ParameterizedTest
    @CsvSource({"120,80,NORMAL", "121,80,ELEVATED", "130,80,ELEVATED", "130,81,HIGH",
        "140,90,HIGH", "141,90,HYPER", "140,91,HYPER", "180,120,HYPER", "181,120,CRISIS", "180,121,CRISIS"})
    void matchesStrictHomeStageBoundaries(int systolic, int diastolic, String stage) {
        var asOf = LocalDate.parse("2026-11-01");
        records(asOf, reading("2021-05-01T08:00Z", 100, 70), reading("2026-11-01T08:00Z", systolic, diastolic));
        var evidence = trend.evidence(user, asOf).orElseThrow();
        assertThat(evidence.current().stage()).isEqualTo(stage);
        assertThat(evidence.onsetDate()).isNull();
        assertThat(evidence.previous()).isNull();
    }

    @Test
    void classifiesTheRoundedAverageAtTheNormalBoundary() {
        var asOf = LocalDate.parse("2026-11-01");
        var history = new BloodPressure[202];
        Arrays.fill(history, reading("2026-11-01T08:00Z", 120, 80));
        history[0] = reading("2021-05-01T08:00Z", 100, 70);
        history[1] = reading("2026-11-01T08:00Z", 121, 80);
        records(asOf, history);
        var current = trend.evidence(user, asOf).orElseThrow().current();
        assertThat(current.systolic()).isEqualByComparingTo("120.00");
        assertThat(current.stage()).isEqualTo("NORMAL");
    }

    @Test
    void missingEitherWindowMakesTheTrendUnavailable() {
        var asOf = LocalDate.parse("2026-11-01");
        records(asOf, reading("2026-11-01T08:00Z", 140, 80));
        assertThat(trend.evidence(user, asOf)).isEmpty();
        records(asOf, reading("2026-09-01T08:00Z", 140, 80));
        assertThat(trend.evidence(user, asOf)).isEmpty();
    }

    @Test
    void agingOutOfALowReadingCanStartAnEpisodeWithoutANewReadingOnItsOnsetDate() {
        var asOf = LocalDate.parse("2026-11-17");
        records(asOf, reading("2026-08-10T09:00Z", 120, 80),
            reading("2026-10-10T08:00Z", 110, 75), reading("2026-11-05T08:00Z", 130, 85),
            reading("2026-11-15T09:00Z", 160, 92));
        var evidence = trend.evidence(user, asOf).orElseThrow();
        assertThat(evidence.onsetDate()).isEqualTo("2026-11-11");
        assertThat(evidence.previous().asOf()).isEqualTo("2026-11-10");
        assertThat(evidence.previous().stage()).isEqualTo("NORMAL");
        assertThat(evidence.current().stage()).isEqualTo("HYPER");
    }

    @Test
    void returnsTheLatestTransitionAfterAnInterveningRecoveryAndRetainsRecoveryEvidence() {
        var recovered = LocalDate.parse("2026-11-06");
        var raisedAgain = LocalDate.parse("2026-11-10");
        var initial = reading("2021-07-01T09:00Z", 120, 80);
        var normal = reading("2026-11-01T09:00Z", 120, 80);
        var worsening = reading("2026-11-03T09:00Z", 124, 80);
        var recovery = reading("2026-11-04T09:00Z", 110, 80);
        records(recovered, initial, normal, worsening, recovery);
        var normalEvidence = trend.evidence(user, recovered).orElseThrow();
        assertThat(normalEvidence.current().stage()).isEqualTo("NORMAL");
        assertThat(normalEvidence.onsetDate()).isNull();
        assertThat(normalEvidence.previous().stage()).isEqualTo("ELEVATED");
        assertThat(normalEvidence.previous().asOf()).isEqualTo("2026-11-03");

        records(raisedAgain, initial, normal, worsening, recovery, reading("2026-11-09T09:00Z", 162, 80));
        var currentEpisode = trend.evidence(user, raisedAgain).orElseThrow();
        assertThat(currentEpisode.onsetDate()).isEqualTo("2026-11-09");
        assertThat(currentEpisode.previous().asOf()).isEqualTo("2026-11-08");
        assertThat(currentEpisode.current().systolic()).isEqualByComparingTo("129");
    }

    @Test
    void detectsAnObservedIntradayCrossingAfterAGapAndUsesTheLastNormalBeforeRecurrence() {
        var date = LocalDate.parse("2026-11-01");
        var baseline = reading("2021-08-01T09:00Z", 120, 80);
        var morning = reading("2026-11-01T09:00Z", 119, 75);
        var afternoon = reading("2026-11-01T17:00Z", 150, 75);
        records(date, baseline, morning, afternoon);
        var first = trend.evidence(user, date).orElseThrow();
        assertThat(first.onsetDate()).isEqualTo(date);
        assertThat(first.previous().asOf()).isEqualTo(date);
        assertThat(first.previous().systolic()).isEqualByComparingTo("119");
        assertThat(first.current().systolic()).isEqualByComparingTo("134.50");

        records(date, baseline, morning, afternoon, reading("2026-11-01T18:00Z", 90, 75), reading("2026-11-01T19:00Z", 150, 75));
        var recurrence = trend.evidence(user, date).orElseThrow();
        assertThat(recurrence.onsetDate()).isEqualTo(date);
        assertThat(recurrence.previous().systolic()).isEqualByComparingTo("119.67");
        assertThat(recurrence.current().systolic()).isEqualByComparingTo("127.25");
    }

    @Test
    void simultaneousReadingsAreOneObservableAverage() {
        var date = LocalDate.parse("2026-11-01");
        records(date, reading("2021-08-01T09:00Z", 120, 80), reading("2026-11-01T09:00Z", 119, 75),
            reading("2026-11-01T09:00Z", 150, 75));
        var evidence = trend.evidence(user, date).orElseThrow();
        assertThat(evidence.onsetDate()).isNull();
        assertThat(evidence.current().systolic()).isEqualByComparingTo("134.50");
    }

    @Test
    void yesterdayNormalDoesNotBridgeAnEmptyWindowBeforeTodaysFirstReading() {
        var date = LocalDate.parse("2026-11-01");
        records(date, reading("2021-08-01T09:00Z", 120, 80), reading("2026-10-01T00:45+02:00", 119, 75),
            reading("2026-11-01T09:00Z", 150, 75));
        var evidence = trend.evidence(user, date).orElseThrow();
        assertThat(evidence.onsetDate()).isNull();
        assertThat(evidence.current().systolic()).isEqualByComparingTo("150");
    }

    @Test
    void neverBridgesAnUnavailablePeriodToInferAnOnset() {
        var asOf = LocalDate.parse("2026-11-01");
        records(asOf, reading("2021-08-01T09:00Z", 120, 80), reading("2026-08-01T09:00Z", 120, 80),
            reading("2026-11-01T09:00Z", 132, 85));
        assertThat(trend.evidence(user, asOf).orElseThrow().onsetDate()).isNull();
    }

    private void records(LocalDate asOf, BloodPressure... readings) {
        when(pressures.findByUserAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, DateTimes.startOfDay(asOf.plusDays(1))))
            .thenReturn(List.of(readings));
    }

    private static BloodPressure reading(String timestamp, int upper, int lower) {
        var reading = new BloodPressure();
        reading.setMeasuredAt(OffsetDateTime.parse(timestamp));
        reading.setUpper(upper);
        reading.setLower(lower);
        return reading;
    }
}
