package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningAssessment;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WarningDirection;
import com.jllado.weightcontrol.domain.WarningMetric;
import com.jllado.weightcontrol.domain.WarningMetricReview;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class WeightReflectionWarnings {
    private static final String GOAL = "No weight warning reasons apply under the scheduled weigh-in criteria.";
    private final WeightReflectionEvidence weights;

    public WeightReflectionWarnings(WeightReflectionEvidence weights) { this.weights = weights; }

    ReflectionWarningProposals.Candidate assess(User user, LocalDate date, boolean active) {
        var evidence = weights.assess(user, date);
        int reasons = evidence.reasons().size();
        if (!active && reasons == 0) return null;

        String status;
        WarningDirection direction;
        if (!evidence.ready()) {
            status = "Weight history is insufficient for reassessment.";
            direction = WarningDirection.INSUFFICIENT_EVIDENCE;
        } else if (reasons == 0) {
            status = "No weight warning reasons apply.";
            direction = WarningDirection.RESOLVED;
        } else {
            status = reasons == 1 ? "One weight warning reason applies." : "Multiple weight warning reasons apply.";
            direction = active ? WarningDirection.UNCHANGED : WarningDirection.WORSENING;
        }

        var observations = new ArrayList<String>();
        observations.add(evidence.lastDate() == null ? "No weight measurement recorded through " + date + "."
            : "Last weight: " + evidence.lastKg().stripTrailingZeros().toPlainString() + " kg on " + evidence.lastDate() + ".");
        for (var reason : evidence.reasons()) observations.add(reason.evidence());
        if (reasons == 0) observations.add("As of " + date + ": " + status);
        var value = evidence.ready() ? BigDecimal.valueOf(reasons) : null;
        var end = evidence.ready() ? date : date.minusDays(1);
        var metric = new WarningMetric("activeWeightReasons", "Active weight warning reasons", "WEIGHT.scheduledWarningReasons",
            WarningMetric.Aggregation.LATEST, "reasons", value, null, BigDecimal.ZERO, evidence.ready() ? 1 : 0, GOAL);
        var metrics = new WarningMetricReview(1, end, evidence.ready(), status, List.of(metric), null);
        var assessment = new WarningAssessment(direction, status, String.join("\n", observations),
            "Record the next scheduled weigh-in.", GOAL, status, end, end, null, null, null,
            direction == WarningDirection.RESOLVED ? status : null, metrics);
        return new ReflectionWarningProposals.Candidate(evidence.onsetDate(), assessment);
    }
}
