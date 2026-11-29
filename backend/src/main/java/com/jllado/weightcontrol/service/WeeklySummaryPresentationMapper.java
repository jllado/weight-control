package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionResponse;
import com.jllado.weightcontrol.domain.MacroTargetComparison;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import com.jllado.weightcontrol.util.DeliveryLanguage;

public final class WeeklySummaryPresentationMapper {
    private WeeklySummaryPresentationMapper() { }
    public record Presentation(List<Highlight> highlights, List<WeeklyRecommendationMapper.Recommendation> recommendations,
        List<NutritionRow> nutritionRows, List<String> periods, WeeklySummaryEmailView.VisualSummary visualSummary) { }
    public record Highlight(String key, String label, String value, String comparison, BigDecimal currentAmount,
        BigDecimal previousAmount, String coverage, int currentWidth, int previousWidth) { }
    public record NutritionRow(String label, String current, String previous, String yearAgo) { }

    public static Presentation create(WeeklySummarySnapshot snapshot, WeeklyReflectionResponse reflection, String source) {
        return create(snapshot, reflection, source, DeliveryLanguage.EN);
    }

    public static Presentation create(WeeklySummarySnapshot snapshot, WeeklyReflectionResponse reflection, String source, DeliveryLanguage copy) {
        var current = snapshot.progress().currentPeriod();
        var previous = snapshot.progress().previousComparablePeriod();
        List<Highlight> highlights = List.of(
            highlight(copy, "sleep", copy.text("Average sleep"), minutes(current.sleep()), minutes(previous.sleep()), "min",
                current.sleep() == null ? copy.text("No nights recorded") : current.sleep().nightCount() + (current.sleep().nightCount() == 1 ? copy.text(" night") : copy.text(" nights"))),
            highlight(copy, "calories", copy.text("Daily calories"), current.calories().averageCalories(), previous.calories().averageCalories(), "kcal",
                current.calories().entryCount() + (current.calories().entryCount() == 1 ? copy.text(" recorded day") : copy.text(" recorded days"))),
            highlight(copy, "workouts", copy.text("Workouts"), BigDecimal.valueOf(current.workouts().workoutCount()), BigDecimal.valueOf(previous.workouts().workoutCount()), "sessions", copy.text("Recorded sessions")),
            highlight(copy, "routines", copy.text("Routines"), current.routineCompletion().percentage(), previous.routineCompletion().percentage(), "pp",
                current.routineCompletion().completed() + "/" + current.routineCompletion().opportunities() + copy.text(" opportunities")),
            new Highlight("records", copy.text("Personal records"), snapshot.personalRecords().size() + copy.text(" new"), "",
                BigDecimal.valueOf(snapshot.personalRecords().size()), null,
                snapshot.personalRecords().isEmpty() ? copy.text("No new records this week") : snapshot.personalRecords().stream()
                    .map(record -> record.label() + (record.subjectLabel() == null ? "" : " — " + record.subjectLabel()) + " · " + record.date())
                    .collect(java.util.stream.Collectors.joining("; ")), 0, 0)
        );
        var recommendations = reflection == null ? List.<WeeklyRecommendationMapper.Recommendation>of()
            : WeeklyRecommendationMapper.from(source, reflection);
        var nutrition = snapshot.nutrition();
        var rows = nutrition == null ? List.<NutritionRow>of() : nutrition.current().measures().stream().map(measure ->
            new NutritionRow(copy.text(measure.label()), nutrient(measure, copy), nutrient(find(nutrition.previous(), measure.key()), copy),
                nutrient(find(nutrition.yearAgo(), measure.key()), copy))).toList();
        return new Presentation(highlights, recommendations, rows, List.of(
            copy.text("Current: ") + current.startDate() + " – " + current.endDate(),
            copy.text("Previous week: ") + previous.startDate() + " – " + previous.endDate(),
            copy.text("52 weeks ago: ") + snapshot.progress().yearAgoComparablePeriod().startDate() + " – " + snapshot.progress().yearAgoComparablePeriod().endDate()),
            new WeeklySummaryEmailViewFactory(copy).visualSummary(snapshot, reflection));
    }
    private static WeeklyNutritionSnapshot.Measure find(WeeklyNutritionSnapshot.Period period, String key) {
        return period.measures().stream().filter(measure -> measure.key().equals(key)).findFirst().orElse(null);
    }
    private static String nutrient(WeeklyNutritionSnapshot.Measure measure, DeliveryLanguage copy) {
        if (measure == null) return copy.text("Not available");
        String intake = measure.average() == null ? copy.text("Not available") : measure.average().stripTrailingZeros().toPlainString() + " " + measure.unit();
        String coverage = measure.eligibleDays() + (measure.eligibleDays() == 1 ? copy.text(" complete day") : copy.text(" complete days"));
        if (measure.totalFoods() > 0) coverage += " · " + measure.coveredFoods() + "/" + measure.totalFoods() + copy.text(" foods covered · ") + measure.estimatedFoods() + copy.text(" estimated");
        String target = measure.target() == null ? copy.text("Target unavailable") : copy.text("Current target ")
            + (measure.comparison() == MacroTargetComparison.MINIMUM ? "≥" : measure.comparison() == MacroTargetComparison.STRICT_MAXIMUM ? "<" : "≤") + measure.target().stripTrailingZeros().toPlainString() + " " + measure.unit();
        return intake + " · " + coverage + " · " + target + (measure.unavailableReason() == null ? "" : " · " + measure.unavailableReason());
    }
    private static Highlight highlight(DeliveryLanguage copy, String key, String label, BigDecimal current, BigDecimal previous, String unit, String coverage) {
        String value = current == null ? copy.text("Not recorded") : key.equals("sleep")
            ? current.setScale(0, RoundingMode.HALF_UP).intValue() / 60 + " h " + current.setScale(0, RoundingMode.HALF_UP).intValue() % 60 + " min"
            : current.setScale(0, RoundingMode.HALF_UP).toPlainString() + (key.equals("routines") ? "%" : " " + copy.text(unit(unit, current)));
        String comparison = current == null || previous == null ? copy.text("Comparison not available")
            : signed(current.subtract(previous)) + " " + copy.text(unit(unit, current.subtract(previous))) + copy.text(" vs previous week");
        BigDecimal maximum = current == null ? previous : previous == null ? current : current.max(previous);
        return new Highlight(key, label, value, comparison, current, previous, coverage, width(current, maximum), width(previous, maximum));
    }
    private static int width(BigDecimal value, BigDecimal maximum) {
        return value == null || maximum.signum() == 0 ? 0 : value.multiply(BigDecimal.valueOf(100)).divide(maximum, 0, RoundingMode.HALF_UP).intValue();
    }
    private static String unit(String unit, BigDecimal value) {
        return unit.equals("sessions") && value.abs().compareTo(BigDecimal.ONE) == 0 ? "session" : unit;
    }
    private static String signed(BigDecimal value) {
        BigDecimal rounded = value.setScale(0, RoundingMode.HALF_UP);
        return (rounded.signum() > 0 ? "+" : "") + rounded.toPlainString();
    }
    private static BigDecimal minutes(WeeklyMetrics.AverageSleep sleep) {
        return sleep == null || sleep.totalSleepSeconds() == null ? null : sleep.totalSleepSeconds().divide(BigDecimal.valueOf(60), 8, RoundingMode.HALF_UP);
    }
}
