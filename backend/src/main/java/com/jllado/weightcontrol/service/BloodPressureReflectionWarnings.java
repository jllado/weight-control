package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.CoachDtos.BloodPressureProposal;
import com.jllado.weightcontrol.api.dto.CoachDtos.BloodPressureProposalAction;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ExistingWarningReview;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.NewWarningReview;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningAssessment;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningReviewEnvelope;
import com.jllado.weightcontrol.domain.CoachWarning;
import com.jllado.weightcontrol.domain.CoachWarningStatus;
import com.jllado.weightcontrol.domain.CoachWarningType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WarningDirection;
import com.jllado.weightcontrol.domain.WarningMetric;
import com.jllado.weightcontrol.domain.WarningMetricReview;
import com.jllado.weightcontrol.repository.CoachWarningRepository;
import com.jllado.weightcontrol.service.BloodPressureWarningTrend.Evidence;
import com.jllado.weightcontrol.service.BloodPressureWarningTrend.ReadingAverage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class BloodPressureReflectionWarnings {
    private static final String GOAL = "The Home trend returns to NORMAL (systolic ≤120 and diastolic ≤80 mmHg).";
    private final BloodPressureWarningTrend trends;
    private final CoachWarningRepository warnings;
    private final ObjectMapper mapper;

    public BloodPressureReflectionWarnings(BloodPressureWarningTrend trends, CoachWarningRepository warnings, ObjectMapper mapper) {
        this.trends = trends;
        this.warnings = warnings;
        this.mapper = mapper;
    }

    public BloodPressureProposal proposal(User user, LocalDate date, Collection<CoachWarning> active) {
        var warning = active.stream().filter(item -> item.getType() == CoachWarningType.BLOOD_PRESSURE_TREND).findFirst().orElse(null);
        var evidence = trends.evidence(user, date).orElse(null);
        if (warning != null) {
            var action = evidence != null && evidence.current().stage().equals("NORMAL")
                ? BloodPressureProposalAction.RESOLVE : BloodPressureProposalAction.REVIEW;
            return new BloodPressureProposal(action, null,
                new ExistingWarningReview(warning.getId(), warning.getVersion(), assessment(date, evidence, action)));
        }
        if (evidence == null || evidence.onsetDate() == null || evidence.current().stage().equals("NORMAL")) return null;
        // A confirmed recovery can separate two episodes with the same Madrid onset date.
        var predecessor = warnings.findFirstByUserAndTypeAndStatusOrderByIdDesc(
            user, CoachWarningType.BLOOD_PRESSURE_TREND, CoachWarningStatus.RESOLVED);
        var episode = "BLOOD_PRESSURE_TREND/" + user.getId() + "/" + evidence.onsetDate()
            + predecessor.map(item -> "/" + item.getId()).orElse("");
        var key = UUID.nameUUIDFromBytes(episode.getBytes(StandardCharsets.UTF_8));
        return new BloodPressureProposal(BloodPressureProposalAction.CREATE,
            new NewWarningReview(key, CoachWarningType.BLOOD_PRESSURE_TREND, evidence.onsetDate(), assessment(date, evidence, BloodPressureProposalAction.CREATE)), null);
    }

    public void validate(User user, WarningReviewEnvelope request, Collection<CoachWarning> active, boolean confirmed) {
        var expected = proposal(user, request.reviewedDate(), active);
        var creates = request.newWarnings().stream().filter(entry -> entry.type() == CoachWarningType.BLOOD_PRESSURE_TREND).toList();
        if (expected == null) {
            if (!creates.isEmpty()) throw changed();
            return;
        }
        var expectedCreates = expected.newWarning() != null ? List.of(expected.newWarning()) : List.of();
        // Compare the approved JSON values, including decimal numbers whose trailing zeros can change in transport.
        if (!mapper.valueToTree(creates).equals(mapper.valueToTree(expectedCreates))) throw changed();
        if (expected.existingReview() != null) {
            var review = expected.existingReview();
            var supplied = request.reviews().stream().filter(entry -> entry.id().equals(review.id())).findFirst().orElse(null);
            if (!mapper.valueToTree(review).equals(mapper.valueToTree(supplied))) throw changed();
        }
        if (!confirmed) throw new BadRequestException("Confirm the reflection and its blood pressure warning proposal before saving");
    }

    private ResponseStatusException changed() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
            "Blood pressure warning proposal changed or is missing; reload active warnings and confirm the updated reflection");
    }

    private WarningAssessment assessment(LocalDate date, Evidence evidence, BloodPressureProposalAction action) {
        var current = evidence == null ? null : evidence.current();
        var previous = evidence == null ? null : evidence.previous();
        var status = current == null ? "Home blood pressure trend is unavailable." : "Home blood pressure trend is " + current.stage() + ".";
        var direction = switch (action) {
            case CREATE -> WarningDirection.WORSENING;
            case RESOLVE -> WarningDirection.RESOLVED;
            case REVIEW -> current == null ? WarningDirection.INSUFFICIENT_EVIDENCE : WarningDirection.UNCHANGED;
        };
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
