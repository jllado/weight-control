package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningAssessment;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WarningDirection;
import com.jllado.weightcontrol.domain.WarningMetric;
import com.jllado.weightcontrol.domain.WarningMetricReview;
import com.jllado.weightcontrol.service.BloodPressureWarningTrend.Evidence;
import com.jllado.weightcontrol.service.BloodPressureWarningTrend.ReadingAverage;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class BloodPressureReflectionWarnings {
    private static final String GOAL = "The Home trend returns to NORMAL (systolic ≤120 and diastolic ≤80 mmHg).";
    private final BloodPressureWarningTrend trends;

    public BloodPressureReflectionWarnings(BloodPressureWarningTrend trends) {
        this.trends = trends;
    }

    ReflectionWarningProposals.Candidate assess(User user, LocalDate date, boolean active) {
        var evidence = trends.evidence(user, date).orElse(null);
        boolean normal = evidence != null && evidence.current().stage().equals("NORMAL");
        WarningDirection direction;
        if (!active) {
            if (evidence == null || evidence.onsetDate() == null || normal) return null;
            direction = WarningDirection.WORSENING;
        } else if (evidence == null) {
            direction = WarningDirection.INSUFFICIENT_EVIDENCE;
        } else {
            direction = normal ? WarningDirection.RESOLVED : WarningDirection.UNCHANGED;
        }
        return new ReflectionWarningProposals.Candidate(evidence == null ? null : evidence.onsetDate(), assessment(date, evidence, direction));
    }

    private WarningAssessment assessment(LocalDate date, Evidence evidence, WarningDirection direction) {
        var current = evidence == null ? null : evidence.current();
        var previous = evidence == null ? null : evidence.previous();
        var status = current == null ? "Home blood pressure trend is unavailable." : "Home blood pressure trend is " + current.stage() + ".";
        var comparison = current == null ? "No Home blood pressure trend is available as of " + date + "."
            : (previous == null ? "Previous Home average is unavailable." : describe("Previous", previous)) + " " + describe("Current", current);
        var end = current == null ? date.minusDays(1) : date;
        var metrics = new WarningMetricReview(1, end, current != null, status, List.of(
            metric("homeSystolic", "Systolic trend", "systolic", current == null ? null : current.systolic(), 120),
            metric("homeDiastolic", "Diastolic trend", "diastolic", current == null ? null : current.diastolic(), 80)), null);
        return new WarningAssessment(direction, status, comparison, "Continue recording home blood pressure.", GOAL,
            status, end, end, previous == null ? null : previous.firstReadingDate(),
            previous == null ? null : previous.lastReadingDate(), null,
            direction == WarningDirection.RESOLVED ? status : null, metrics);
    }

    private String describe(String period, ReadingAverage average) {
        return "%s Home average as of %s: %s/%s mmHg (%s), readings %s to %s.".formatted(period, average.asOf(),
            average.systolic().stripTrailingZeros().toPlainString(), average.diastolic().stripTrailingZeros().toPlainString(),
            average.stage(), average.firstReadingDate(), average.lastReadingDate());
    }

    private WarningMetric metric(String key, String label, String field, BigDecimal value, int maximum) {
        return new WarningMetric(key, label, "HOME.bloodPressureTrend." + field, WarningMetric.Aggregation.LATEST,
            "mmHg", value, null, BigDecimal.valueOf(maximum), value == null ? 0 : 1, GOAL);
    }
}
