package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.util.DateTimes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class BloodPressureWarningTrend {
    public record ReadingAverage(LocalDate asOf, LocalDate firstReadingDate, LocalDate lastReadingDate,
                                 BigDecimal systolic, BigDecimal diastolic, String stage) {
        private boolean normal() {
            return "NORMAL".equals(stage);
        }
    }

    public record Evidence(LocalDate onsetDate, ReadingAverage previous, ReadingAverage current) { }

    private final BloodPressureRepository pressures;

    public BloodPressureWarningTrend(BloodPressureRepository pressures) {
        this.pressures = pressures;
    }

    public Optional<Evidence> evidence(User user, LocalDate asOf) {
        var history = new History(pressures.findByUserAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, DateTimes.startOfDay(asOf.plusDays(1))));
        var window = history.window(asOf, history.readings.size());
        var current = history.average(window);
        if (current == null) return Optional.empty();

        ReadingAverage lastComparable = null;
        while (true) {
            var previousWindow = history.previous(window);
            var previous = history.average(previousWindow);
            if (previous == null) return Optional.of(new Evidence(null, lastComparable, current));
            if (previous.normal() != current.normal()) {
                return Optional.of(new Evidence(current.normal() ? null : window.date(), previous, current));
            }
            if (lastComparable == null) lastComparable = previous;
            window = previousWindow;
        }
    }

    private record Window(LocalDate date, int first, int end) { }

    private static final class History {
        private final List<BloodPressure> readings;
        private final long[] systolicSums;
        private final long[] diastolicSums;

        private History(List<BloodPressure> readings) {
            this.readings = readings;
            systolicSums = new long[readings.size() + 1];
            diastolicSums = new long[readings.size() + 1];
            for (int i = 0; i < readings.size(); i++) {
                systolicSums[i + 1] = systolicSums[i] + readings.get(i).getUpper();
                diastolicSums[i + 1] = diastolicSums[i] + readings.get(i).getLower();
            }
        }

        private Window window(LocalDate date, int end) {
            // Home parses the ISO dashboard date at UTC midnight, then subtracts one local calendar month.
            var reference = LocalDateTime.ofInstant(date.atStartOfDay(ZoneOffset.UTC).toInstant(), DateTimes.USER_ZONE);
            var start = reference.minusMonths(1).atZone(DateTimes.USER_ZONE).toInstant();
            return new Window(date, firstIndexAtOrAfter(start), end);
        }

        private Window previous(Window window) {
            var midnight = DateTimes.startOfDay(window.date()).toInstant();
            var yesterday = window(window.date().minusDays(1), firstIndexAtOrAfter(midnight));
            if (window.end() == yesterday.end()) return yesterday;

            var latest = readings.get(window.end() - 1).getMeasuredAt().toInstant();
            if (latest.equals(midnight)) return yesterday;
            int beforeReadings = firstIndexAtOrAfter(latest);
            // Skip a midnight with identical membership. Expiry and a later first reading are separate observable changes.
            if (beforeReadings == yesterday.end() && window.first() == yesterday.first()) return yesterday;
            return new Window(window.date(), window.first(), beforeReadings);
        }

        private ReadingAverage average(Window window) {
            int first = window.first();
            int end = window.end();
            // Home also requires a previous average. Its latest reading before start always belongs to its own baseline window.
            if (first == 0 || first == end) return null;

            BigDecimal systolic = average(systolicSums, first, end);
            BigDecimal diastolic = average(diastolicSums, first, end);
            return new ReadingAverage(window.date(), DateTimes.toLocalDate(readings.get(first).getMeasuredAt()),
                DateTimes.toLocalDate(readings.get(end - 1).getMeasuredAt()), systolic, diastolic, stage(systolic, diastolic));
        }

        private int firstIndexAtOrAfter(Instant time) {
            int low = 0;
            int high = readings.size();
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (readings.get(middle).getMeasuredAt().toInstant().isBefore(time)) low = middle + 1;
                else high = middle;
            }
            return low;
        }

        private static BigDecimal average(long[] sums, int first, int end) {
            double mean = (double) (sums[end] - sums[first]) / (end - first);
            return BigDecimal.valueOf(Math.round(mean * 100), 2);
        }

        private static String stage(BigDecimal systolic, BigDecimal diastolic) {
            double upper = systolic.doubleValue();
            double lower = diastolic.doubleValue();
            if (upper > 180 || lower > 120) return "CRISIS";
            if (upper > 140 || lower > 90) return "HYPER";
            if (upper > 130 || lower > 80) return "HIGH";
            if (upper > 120) return "ELEVATED";
            return "NORMAL";
        }
    }
}
