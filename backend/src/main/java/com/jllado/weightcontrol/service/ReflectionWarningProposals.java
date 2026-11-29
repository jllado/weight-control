package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.CoachDtos.ReflectionProposalAction;
import com.jllado.weightcontrol.api.dto.CoachDtos.ReflectionWarningProposal;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ExistingWarningReview;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.NewWarningReview;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningAssessment;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.WarningReviewEnvelope;
import com.jllado.weightcontrol.domain.CoachWarning;
import com.jllado.weightcontrol.domain.CoachWarningStatus;
import com.jllado.weightcontrol.domain.CoachWarningType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WarningDirection;
import com.jllado.weightcontrol.repository.CoachWarningRepository;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ReflectionWarningProposals {
    record Candidate(LocalDate onsetDate, WarningAssessment assessment) {}
    record Proposals(ReflectionWarningProposal bloodPressure, ReflectionWarningProposal weight) {}

    private final BloodPressureReflectionWarnings pressure;
    private final WeightReflectionWarnings weight;
    private final CoachWarningRepository warnings;
    private final ObjectMapper mapper;

    public ReflectionWarningProposals(BloodPressureReflectionWarnings pressure, WeightReflectionWarnings weight,
                                     CoachWarningRepository warnings, ObjectMapper mapper) {
        this.pressure = pressure;
        this.weight = weight;
        this.warnings = warnings;
        this.mapper = mapper;
    }

    Proposals current(User user, LocalDate date, Collection<CoachWarning> active) {
        var activePressure = find(active, CoachWarningType.BLOOD_PRESSURE_TREND);
        var activeWeight = find(active, CoachWarningType.WEIGHT_TREND);
        return new Proposals(
            proposal(user, CoachWarningType.BLOOD_PRESSURE_TREND, activePressure, pressure.assess(user, date, activePressure != null)),
            proposal(user, CoachWarningType.WEIGHT_TREND, activeWeight, weight.assess(user, date, activeWeight != null)));
    }

    private CoachWarning find(Collection<CoachWarning> active, CoachWarningType type) {
        return active.stream().filter(warning -> warning.getType() == type).findFirst().orElse(null);
    }

    private ReflectionWarningProposal proposal(User user, CoachWarningType type, CoachWarning active, Candidate candidate) {
        if (candidate == null) return null;
        if (active != null) {
            var action = candidate.assessment().direction() == WarningDirection.RESOLVED
                ? ReflectionProposalAction.RESOLVE : ReflectionProposalAction.REVIEW;
            return new ReflectionWarningProposal(action, null, new ExistingWarningReview(active.getId(), active.getVersion(), candidate.assessment()));
        }
        // A confirmed recovery can separate two episodes with the same Madrid onset date.
        var predecessor = warnings.findFirstByUserAndTypeAndStatusOrderByIdDesc(user, type, CoachWarningStatus.RESOLVED);
        var episode = type + "/" + user.getId() + "/" + candidate.onsetDate() + predecessor.map(item -> "/" + item.getId()).orElse("");
        var key = UUID.nameUUIDFromBytes(episode.getBytes(StandardCharsets.UTF_8));
        return new ReflectionWarningProposal(ReflectionProposalAction.CREATE,
            new NewWarningReview(key, type, candidate.onsetDate(), candidate.assessment()), null);
    }

    void validate(User user, WarningReviewEnvelope request, Collection<CoachWarning> active, boolean savingWithoutConsent) {
        var expected = current(user, request.reviewedDate(), active);
        validateEntry(CoachWarningType.BLOOD_PRESSURE_TREND, expected.bloodPressure(), request);
        validateEntry(CoachWarningType.WEIGHT_TREND, expected.weight(), request);
        if (savingWithoutConsent && (expected.bloodPressure() != null || expected.weight() != null))
            throw new BadRequestException("Confirm the reflection and its warning proposals before saving");
    }

    private void validateEntry(CoachWarningType type, ReflectionWarningProposal expected, WarningReviewEnvelope request) {
        var creates = request.newWarnings().stream().filter(entry -> entry.type() == type).toList();
        if (expected == null) {
            if (!creates.isEmpty()) throw changed(type);
            return;
        }
        var expectedCreates = expected.newWarning() != null ? List.of(expected.newWarning()) : List.of();
        // JSON numeric equality accepts insignificant trailing zeros in the approved payload.
        if (!mapper.valueToTree(creates).equals(mapper.valueToTree(expectedCreates))) throw changed(type);
        if (expected.existingReview() != null) {
            var review = expected.existingReview();
            var supplied = request.reviews().stream().filter(entry -> entry.id().equals(review.id())).findFirst().orElse(null);
            if (!mapper.valueToTree(review).equals(mapper.valueToTree(supplied))) throw changed(type);
        }
    }

    private ResponseStatusException changed(CoachWarningType type) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
            type + " warning proposal changed or is missing; reload active warnings and confirm the updated reflection");
    }
}
