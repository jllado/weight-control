package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.OverallProgressDtos.MetricContribution;
import com.jllado.weightcontrol.api.dto.OverallProgressDtos.Observation;
import com.jllado.weightcontrol.api.dto.OverallProgressDtos.OverallProgressResponse;
import com.jllado.weightcontrol.api.dto.OverallProgressDtos.RecentMetric;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.*;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

@Service
@Transactional
public class OverallProgressService {
    private static final List<MetricSpec> SPECS = List.of(
        new MetricSpec("Routine completion", 30, 5, 1), new MetricSpec("Body fat", 20, 1, -1),
        new MetricSpec("Blood pressure", 15, 1, -1), new MetricSpec("Sleep quality", 10, 1, 1),
        new MetricSpec("Muscle mass", 10, .5, 1), new MetricSpec("Workout performance", 10, 10, 1),
        new MetricSpec("Overnight heart rate", 5, 10, -1)
    );

    private static final MetricResult INSUFFICIENT = new MetricResult(null, "Not enough observations in both comparison periods.");

    private final DailyStatusRepository statusRepository;
    private final WeightRepository weightRepository;
    private final BloodPressureRepository pressureRepository;
    private final SleepRepository sleepRepository;
    private final WorkoutRepository workoutRepository;
    private final OvernightHeartRateService heartRateService;

    public OverallProgressService(DailyStatusRepository statusRepository, WeightRepository weightRepository,
                                  BloodPressureRepository pressureRepository, SleepRepository sleepRepository,
                                  WorkoutRepository workoutRepository, OvernightHeartRateService heartRateService) {
        this.statusRepository = statusRepository;
        this.weightRepository = weightRepository;
        this.pressureRepository = pressureRepository;
        this.sleepRepository = sleepRepository;
        this.workoutRepository = workoutRepository;
        this.heartRateService = heartRateService;
    }

    public OverallProgressResponse get(User user, LocalDate selectedDate) {
        LocalDate lastCompleted = LocalDate.now(DateTimes.USER_ZONE).minusDays(1);
        LocalDate end = selectedDate.isAfter(lastCompleted) ? lastCompleted : selectedDate;
        LocalDate currentStart = end.minusDays(29), previousEnd = currentStart.minusDays(1), previousStart = previousEnd.minusDays(29);
        var current = window(user, currentStart, end);
        var previous = window(user, previousStart, previousEnd);
        List<MetricContribution> contributions = new ArrayList<>();
        add(contributions, SPECS.get(0), routineChange(current, previous));
        add(contributions, SPECS.get(1), measurementChange(current, previous, Weight::getFatPercentage, true));
        add(contributions, SPECS.get(2), pressureChange(current.pressures, previous.pressures));
        add(contributions, SPECS.get(3), sleepChange(current, previous));
        add(contributions, SPECS.get(4), measurementChange(current, previous, Weight::getMuscle, false));
        var recentWorkouts = workoutSeries(current.workouts);
        add(contributions, SPECS.get(5), workoutChange(recentWorkouts, current.trend, workoutSeries(previous.workouts), previous.trend));
        var heartRate = heartRateService.analysis(user, end);
        add(contributions, SPECS.get(6), heartRateChange(heartRate.fraction(currentStart, end), heartRate.fraction(previousStart, previousEnd)));
        BigDecimal totalWeight = contributions.stream().filter(MetricContribution::included).map(MetricContribution::weight).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal score = totalWeight.signum() == 0 ? null : contributions.stream().filter(MetricContribution::included)
            .map(c -> c.normalizedContribution().multiply(c.weight())).reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(totalWeight, 4, RoundingMode.HALF_UP);
        String status = classify(score);
        var recentMetrics = recentMetrics(current, previous.sleeps, recentWorkouts, heartRate, currentStart, end);
        var categories = Map.of(
            "weight", routineDays(current.statuses, DailyStatus::getTotalWeightRoutines, DailyStatus::getWeightPercentage),
            "bloodPressure", routineDays(current.statuses, DailyStatus::getTotalBloodPressureRoutines, DailyStatus::getBloodPressurePercentage),
            "flexibility", routineDays(current.statuses, DailyStatus::getTotalFlexibilityRoutines, DailyStatus::getFlexibilityPercentage),
            "mind", routineDays(current.statuses, DailyStatus::getTotalMindRoutines, DailyStatus::getMindPercentage)
        );
        return new OverallProgressResponse(status, score, currentStart, end, previousStart, previousEnd, List.copyOf(contributions), recentMetrics, categories);
    }

    private List<RecentMetric> recentMetrics(Window current, List<Sleep> previousSleeps,
        Map<String, Map<LocalDate, Double>> workouts, OvernightHeartRateAnalysis.Result heartRate, LocalDate start, LocalDate end) {
        var weights = byDay(current.weights, weight -> DateTimes.toLocalDate(weight.getMeasuredAt()));
        var pressures = byDay(current.pressures, pressure -> DateTimes.toLocalDate(pressure.getMeasuredAt()));
        var workoutDays = workouts.values().stream().map(series -> series.entrySet().stream()
            .sorted(Map.Entry.comparingByKey()).map(entry -> new Observation(entry.getKey(), entry.getValue())).toList()).toList();
        var assessedNights = new ArrayList<Observation>();
        start.datesUntil(end.plusDays(1)).forEach(date -> {
            var night = heartRate.fraction(date, date);
            if (night.assessable() > 0) assessedNights.add(new Observation(date, night.elevated() * 100));
        });
        return List.of(
            SPECS.get(0).daily(routineDays(current.statuses, DailyStatus::getTotalRoutines, DailyStatus::getRoutinesPercentage)),
            SPECS.get(1).daily(observations(weights, day -> average(day, Weight::getFatPercentage))),
            SPECS.get(2).daily(observations(pressures, this::pressureStage)),
            SPECS.get(3).daily(sleepDays(previousSleeps, current.sleeps, start)),
            SPECS.get(4).daily(observations(weights, day -> average(day, Weight::getMuscle))),
            SPECS.get(5).recent(workoutDays, true),
            SPECS.get(6).daily(assessedNights)
        );
    }

    private List<Observation> routineDays(List<DailyStatus> statuses, ToIntFunction<DailyStatus> scheduled,
                                          Function<DailyStatus, BigDecimal> percentage) {
        return statuses.stream().filter(day -> scheduled.applyAsInt(day) > 0)
            .map(day -> new Observation(day.getStatusDate(), percentage.apply(day).doubleValue())).toList();
    }

    private static <T> NavigableMap<LocalDate, List<T>> byDay(List<T> records, Function<T, LocalDate> date) {
        return records.stream().collect(Collectors.groupingBy(date, TreeMap::new, Collectors.toList()));
    }

    private static <T> List<Observation> observations(Map<LocalDate, List<T>> days, ToDoubleFunction<List<T>> value) {
        return days.entrySet().stream().map(entry -> new Observation(entry.getKey(), value.applyAsDouble(entry.getValue()))).toList();
    }

    private List<Observation> sleepDays(List<Sleep> previous, List<Sleep> current, LocalDate start) {
        var days = byDay(SleepStatusCalculator.completeSleeps(Stream.concat(previous.stream(), current.stream()).toList()), Sleep::getSleepDate);
        var observations = new ArrayList<Observation>();
        days.tailMap(start, true).forEach((date, night) -> {
            var week = days.subMap(date.minusDays(6), true, date, true);
            // Duration and efficiency belong to this night. The regularity criterion requires seven distinct nights.
            if (week.size() == 7) {
                var sleeps = week.values().stream().flatMap(List::stream).toList();
                int score = SleepStatusCalculator.durationAndEfficiencyScore(night) + SleepStatusCalculator.regularityScore(sleeps);
                observations.add(new Observation(date, score));
            }
        });
        return observations;
    }

    static String classify(BigDecimal score) {
        return score == null ? null : score.compareTo(BigDecimal.ONE) >= 0 ? "STRONGLY_IMPROVING"
            : score.compareTo(new BigDecimal("0.2")) > 0 ? "SLIGHTLY_IMPROVING"
            : score.compareTo(new BigDecimal("-0.2")) >= 0 ? "STABLE"
            : score.compareTo(BigDecimal.ONE.negate()) <= 0 ? "STRONGLY_DECLINING" : "SLIGHTLY_DECLINING";
    }

    private Window window(User user, LocalDate start, LocalDate end) {
        return new Window(new TrendWindow(end),
            statusRepository.findByUserAndStatusDateBetweenOrderByStatusDateAsc(user, start, end),
            weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, DateTimes.startOfDay(start), DateTimes.startOfDay(end.plusDays(1))),
            pressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, DateTimes.startOfDay(start), DateTimes.startOfDay(end.plusDays(1))),
            sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(user, start, end),
            workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, start, end)
        );
    }

    private void add(List<MetricContribution> out, MetricSpec spec, MetricResult result) {
        boolean included = result.change != null;
        BigDecimal raw = included ? BigDecimal.valueOf(result.change) : null;
        BigDecimal normalized = included ? BigDecimal.valueOf(Math.max(-2, Math.min(2, result.change / spec.unit))) : null;
        out.add(new MetricContribution(spec.name, included, BigDecimal.valueOf(spec.weight), raw, normalized, result.explanation));
    }

    private MetricResult routineChange(Window current, Window previous) {
        if (current.statuses.size() < 7 || previous.statuses.size() < 7) return INSUFFICIENT;
        var a = current.trend.average(current.statuses, DailyStatus::getStatusDate, DailyStatus::getRoutinesPercentage);
        var b = previous.trend.average(previous.statuses, DailyStatus::getStatusDate, DailyStatus::getRoutinesPercentage);
        double change = a.subtract(b).doubleValue();
        return new MetricResult(change, "Average routine completion changed by " + round(change) + " percentage points.");
    }

    private MetricResult measurementChange(Window current, Window previous, Function<Weight, BigDecimal> value, boolean lowerIsBetter) {
        var a = byDay(current.weights, weight -> DateTimes.toLocalDate(weight.getMeasuredAt()));
        var b = byDay(previous.weights, weight -> DateTimes.toLocalDate(weight.getMeasuredAt()));
        if (a.size() < 3 || b.size() < 3) return INSUFFICIENT;
        Function<Map.Entry<LocalDate, List<Weight>>, BigDecimal> dailyMean =
            day -> BigDecimal.valueOf(average(day.getValue(), value));
        double change = current.trend.average(a.entrySet(), Map.Entry::getKey, dailyMean)
            .subtract(previous.trend.average(b.entrySet(), Map.Entry::getKey, dailyMean)).doubleValue();
        return new MetricResult(lowerIsBetter ? -change : change, "Average " + (lowerIsBetter ? "body-fat percentage" : "muscle mass") + " changed by " + round(change) + (lowerIsBetter ? " percentage points." : " kg."));
    }

    private MetricResult pressureChange(List<BloodPressure> current, List<BloodPressure> previous) {
        if (distinctDates(current, BloodPressure::getMeasuredAt) < 3 || distinctDates(previous, BloodPressure::getMeasuredAt) < 3) return INSUFFICIENT;
        int before = pressureStage(current), after = pressureStage(previous);
        // A lower stage is favorable; invert so favorable movement has a positive sign.
        return new MetricResult((double) (after - before), "Average blood-pressure stage moved " + (after < before ? "toward the favorable end" : after > before ? "toward the unfavorable end" : "not at all") + ".");
    }

    private int pressureStage(List<BloodPressure> values) {
        int upper = (int) Math.round(values.stream().mapToInt(BloodPressure::getUpper).average().orElseThrow());
        int lower = (int) Math.round(values.stream().mapToInt(BloodPressure::getLower).average().orElseThrow());
        if (upper > 180 || lower > 120) return 4;
        if (upper > 140 || lower > 90) return 3;
        if (upper > 130 || lower > 80) return 2;
        if (upper > 120 && lower <= 80) return 1;
        return 0;
    }

    private MetricResult sleepChange(Window current, Window previous) {
        List<Sleep> validCurrent = SleepStatusCalculator.completeSleeps(current.sleeps), validPrevious = SleepStatusCalculator.completeSleeps(previous.sleeps);
        if (validCurrent.stream().map(Sleep::getSleepDate).distinct().count() < 7 || validPrevious.stream().map(Sleep::getSleepDate).distinct().count() < 7) return INSUFFICIENT;
        double change = SleepStatusCalculator.score(validCurrent, s -> current.trend.weight(s.getSleepDate()))
            - SleepStatusCalculator.score(validPrevious, s -> previous.trend.weight(s.getSleepDate()));
        return new MetricResult(change, "Existing four-criterion sleep score changed by " + round(change) + " points.");
    }

    private MetricResult heartRateChange(OvernightHeartRateAnalysis.Fraction current, OvernightHeartRateAnalysis.Fraction previous) {
        String fractions = "Of the assessable nights, %d/%d in the current 30 days and %d/%d in the previous 30 days were elevated."
            .formatted(current.elevated(), current.assessable(), previous.elevated(), previous.assessable());
        if (current.assessable() < 7 || previous.assessable() < 7) {
            return new MetricResult(null, fractions + " Each period needs at least seven assessable nights.");
        }
        double change = 100.0 * (previous.elevated() * current.assessable() - current.elevated() * previous.assessable())
            / (previous.assessable() * current.assessable());
        return new MetricResult(change, fractions + " A smaller share improves the score.");
    }

    private MetricResult workoutChange(Map<String, Map<LocalDate, Double>> a, TrendWindow current,
                                      Map<String, Map<LocalDate, Double>> b, TrendWindow previous) {
        List<Double> changes = a.entrySet().stream().filter(e -> b.containsKey(e.getKey()))
            .filter(e -> e.getValue().size() >= 2 && b.get(e.getKey()).size() >= 2)
            .map(e -> {
                double before = previous.average(b.get(e.getKey()).entrySet(), Map.Entry::getKey, day -> BigDecimal.valueOf(day.getValue())).doubleValue();
                double after = current.average(e.getValue().entrySet(), Map.Entry::getKey, day -> BigDecimal.valueOf(day.getValue())).doubleValue();
                return before > 0 ? (after - before) * 100 / before : Double.NaN;
            }).filter(Double::isFinite).toList();
        if (changes.isEmpty()) return INSUFFICIENT;
        double change = changes.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        return new MetricResult(change, "Comparable exercise daily bests changed by an average " + round(change) + " percent.");
    }

    private Map<String, Map<LocalDate, Double>> workoutSeries(List<Workout> workouts) {
        Map<String, Map<LocalDate, Double>> series = new HashMap<>();
        for (Workout workout : workouts) for (WorkoutLine line : workout.getLines()) {
            Exercise exercise = line.getExercise();
            if (exercise.getExerciseType() != ExerciseType.TRAINING) continue;
            Map<String, Double> daily = new HashMap<>();
            for (WorkoutSegment segment : line.getSegments()) {
                if (segment.isSkipped()) continue;
                if (exercise.getTrackingMode() == ExerciseTrackingMode.REPS && segment.getWeight() != null && segment.getRepetitions() != null) {
                    daily.merge("repetitions@" + segment.getWeight().stripTrailingZeros().toPlainString(), segment.getRepetitions().doubleValue(), Math::max);
                } else if (exercise.getTrackingMode() == ExerciseTrackingMode.SECONDS && segment.getDurationSeconds() != null) {
                    String load = segment.getWeight() == null ? "0" : segment.getWeight().stripTrailingZeros().toPlainString();
                    daily.merge("duration@" + load, segment.getDurationSeconds().doubleValue(), Math::max);
                } else if (exercise.getTrackingMode() == ExerciseTrackingMode.CARDIO) {
                    if (segment.getDistanceKm() != null) daily.merge("distance", segment.getDistanceKm().doubleValue(), Math::max);
                    if (segment.getDurationSeconds() != null) daily.merge("duration", segment.getDurationSeconds().doubleValue(), Math::max);
                    if (exercise.getCardioMetric() == CardioMetric.SPEED_KPH && segment.getSpeedKph() != null) daily.merge("speed", segment.getSpeedKph().doubleValue(), Math::max);
                    if (exercise.getCardioMetric() == CardioMetric.CADENCE_RPM && segment.getCadenceRpm() != null) daily.merge("cadence", segment.getCadenceRpm().doubleValue(), Math::max);
                }
            }
            daily.forEach((metric, value) -> series.computeIfAbsent(exercise.getId() + ":" + metric, ignored -> new HashMap<>()).merge(workout.getWorkoutDate(), value, Math::max));
        }
        return series;
    }

    private <T> long distinctDates(List<T> values, Function<T, java.time.OffsetDateTime> date) { return values.stream().map(date).map(DateTimes::toLocalDate).distinct().count(); }
    private double average(List<Weight> values, Function<Weight, BigDecimal> field) { return values.stream().map(field).mapToDouble(BigDecimal::doubleValue).average().orElseThrow(); }
    private double round(double n) { return Math.round(n * 10) / 10d; }

    private record Window(TrendWindow trend, List<DailyStatus> statuses, List<Weight> weights, List<BloodPressure> pressures, List<Sleep> sleeps, List<Workout> workouts) {}
    private record MetricSpec(String name, int weight, double unit, int favorableDirection) {
        RecentMetric daily(List<Observation> days) { return recent(List.of(days), false); }
        RecentMetric recent(List<List<Observation>> series, boolean relative) {
            return new RecentMetric(name, weight, unit, favorableDirection, relative, series);
        }
    }
    private record MetricResult(Double change, String explanation) {}
}
