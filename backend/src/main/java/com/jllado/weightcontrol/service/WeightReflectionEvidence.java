package com.jllado.weightcontrol.service;

import static com.jllado.weightcontrol.domain.RoutineAutomaticTrigger.WEIGHT_MEASUREMENT;
import static com.jllado.weightcontrol.domain.RoutineCadence.WEEKLY;
import static com.jllado.weightcontrol.service.PlanningWeekService.period;

import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Weight;
import com.jllado.weightcontrol.repository.RoutineRepository;
import com.jllado.weightcontrol.repository.WeightRepository;
import com.jllado.weightcontrol.service.PlanningWeekService.Period;
import com.jllado.weightcontrol.util.DateTimes;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class WeightReflectionEvidence {
    private static final BigDecimal HIGH_KG = BigDecimal.valueOf(70);
    private static final int OVERDUE_DAYS = 15;
    private static final int MISSED_WINDOW_WEEKS = 4;

    public enum Code { HIGH_WEIGHT, OVERDUE_WEIGH_IN, MISSED_WEEKS }

    public record Reason(Code code, LocalDate onsetDate, String evidence) { }

    public record Assessment(LocalDate asOf, LocalDate lastDate, BigDecimal lastKg, int consecutiveHighWeeks,
                             Long daysSinceLast, int missedWeeks, List<Reason> reasons, boolean ready) {
        public LocalDate onsetDate() {
            return reasons.stream().map(Reason::onsetDate).min(LocalDate::compareTo).orElse(null);
        }
    }

    private final WeightRepository weights;
    private final RoutineRepository routines;

    public WeightReflectionEvidence(WeightRepository weights, RoutineRepository routines) {
        this.weights = weights;
        this.routines = routines;
    }

    public Assessment assess(User user, LocalDate asOf) {
        var readings = weights.findByUserAndMeasuredAtLessThanOrderByMeasuredAtAscIdAsc(user, DateTimes.startOfDay(asOf.plusDays(1)));
        var schedule = routines.findFirstByUserAndCadenceAndAutomaticTriggerOrderByStartDateAsc(user, WEEKLY, WEIGHT_MEASUREMENT)
            .map(routine -> DateTimes.toLocalDate(routine.getStartDate()));
        var trackingStart = user.getCreatedAt().atZone(DateTimes.USER_ZONE).toLocalDate();
        if (schedule.isPresent() && schedule.get().isAfter(trackingStart)) trackingStart = schedule.get();
        // A real imported weight can establish earlier tracking; a seeded routine start cannot predate registration on its own.
        if (!readings.isEmpty() && date(readings.getFirst()).isBefore(trackingStart)) trackingStart = date(readings.getFirst());
        var weeks = readings.stream().collect(Collectors.groupingBy(weight -> period(user, date(weight))));

        var high = HighRun.NONE;
        var misses = new MissedWeeks();
        for (var week = period(user, trackingStart); !week.start().isAfter(asOf); week = period(user, week.end().plusDays(1))) {
            var bucket = weeks.getOrDefault(week, List.of());
            boolean completed = week.end().isBefore(asOf);
            if (completed || !bucket.isEmpty()) high = high.include(bucket);
            if (schedule.isPresent() && completed && !week.start().isBefore(trackingStart)) misses.include(week, bucket.isEmpty());
        }

        var reasons = new ArrayList<Reason>();
        if (high.weeks() >= 2) reasons.add(high.reason());
        var last = readings.isEmpty() ? null : readings.getLast();
        var lastDate = last == null ? null : date(last);
        Long daysSinceLast = lastDate == null ? null : ChronoUnit.DAYS.between(lastDate, asOf);
        if (daysSinceLast != null && daysSinceLast >= OVERDUE_DAYS) {
            reasons.add(new Reason(Code.OVERDUE_WEIGH_IN, lastDate.plusDays(OVERDUE_DAYS),
                "%d days since the last weigh-in on %s.".formatted(daysSinceLast, lastDate)));
        }
        if (misses.onset != null) reasons.add(misses.reason());
        return new Assessment(asOf, lastDate, last == null ? null : last.getWeight(), high.weeks(), daysSinceLast,
            misses.count(), List.copyOf(reasons), last != null || misses.onset != null);
    }

    private record HighRun(int weeks, LocalDate onset, Weight previous, Weight latest) {
        private static final HighRun NONE = new HighRun(0, null, null, null);

        private HighRun include(List<Weight> bucket) {
            if (bucket.isEmpty() || !high(bucket.getLast())) return NONE;
            var nextOnset = onset;
            if (weeks > 0) {
                int firstHigh = bucket.size() - 1;
                while (firstHigh > 0 && high(bucket.get(firstHigh - 1))) firstHigh--;
                // Another high reading preserves onset. A lower reading in this same week ended the previous concern.
                if (weeks == 1 || firstHigh > 0) nextOnset = date(bucket.get(firstHigh));
            }
            return new HighRun(weeks + 1, nextOnset, latest, bucket.getLast());
        }

        private static boolean high(Weight reading) {
            return reading.getWeight().compareTo(HIGH_KG) >= 0;
        }

        private Reason reason() {
            return new Reason(Code.HIGH_WEIGHT, onset,
                "Weighed at least 70 kg in %d consecutive scheduled weeks (%s kg on %s and %s kg on %s).".formatted(
                    weeks, previous.getWeight().stripTrailingZeros().toPlainString(), date(previous),
                    latest.getWeight().stripTrailingZeros().toPlainString(), date(latest)));
        }
    }

    private static final class MissedWeeks {
        private record Opportunity(Period period, boolean missed) { }

        private final ArrayDeque<Opportunity> recent = new ArrayDeque<>();
        private LocalDate onset;

        private void include(Period week, boolean missing) {
            if (recent.size() == MISSED_WINDOW_WEEKS) recent.removeFirst();
            recent.addLast(new Opportunity(week, missing));
            if (count() < 2) onset = null;
            else if (onset == null) onset = week.end().plusDays(1);
        }

        private int count() {
            return (int) recent.stream().filter(Opportunity::missed).count();
        }

        private Reason reason() {
            var ranges = recent.stream().filter(Opportunity::missed).map(Opportunity::period)
                .map(week -> week.start() + " to " + week.end()).collect(Collectors.joining(", "));
            return new Reason(Code.MISSED_WEEKS, onset, "Missed %d of the last %d completed scheduled weeks (%s)."
                .formatted(count(), recent.size(), ranges));
        }
    }

    private static LocalDate date(Weight weight) {
        return DateTimes.toLocalDate(weight.getMeasuredAt());
    }
}
