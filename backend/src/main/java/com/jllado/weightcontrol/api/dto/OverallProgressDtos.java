package com.jllado.weightcontrol.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class OverallProgressDtos {
    private OverallProgressDtos() {}

    public record OverallProgressResponse(String status, BigDecimal score, LocalDate currentStart, LocalDate currentEnd,
                                          LocalDate previousStart, LocalDate previousEnd,
                                          List<MetricContribution> contributions, List<RecentMetric> recentMetrics,
                                          Map<String, List<Observation>> routineCategoryDays) {}

    /** Separate series identify comparable measurements, e.g. repetitions at the same load. */
    public record RecentMetric(String metric, int weight, double unit, int favorableDirection,
                               boolean relative, List<List<Observation>> series) {}

    public record Observation(LocalDate date, double value) {}

    public record MetricContribution(String metric, boolean included, BigDecimal weight, BigDecimal change,
                                     BigDecimal normalizedContribution, String explanation) {}
}
