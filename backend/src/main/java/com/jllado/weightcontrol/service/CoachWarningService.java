package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.CoachDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.jllado.weightcontrol.util.DateTimes;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CoachWarningService {
    private final CoachWarningRepository warnings;
    private final CoachWarningRevisionRepository revisions;
    private final EntityManager entityManager;
    private final ObjectMapper mapper;
    private final WarningMetricEvaluator metricEvaluator;
    private final WarningCreationEligibility creationEligibility;
    private final ReflectionWarningProposals proposals;

    public CoachWarningService(CoachWarningRepository warnings, CoachWarningRevisionRepository revisions, EntityManager entityManager, ObjectMapper mapper, WarningMetricEvaluator metricEvaluator, WarningCreationEligibility creationEligibility, ReflectionWarningProposals proposals) {
        this.warnings = warnings;
        this.revisions = revisions;
        this.entityManager = entityManager;
        this.mapper = mapper;
        this.metricEvaluator = metricEvaluator;
        this.creationEligibility = creationEligibility;
        this.proposals = proposals;
    }

    @Transactional(readOnly = true)
    public WarningReadResponse read(User user, WarningView view, Long id, int page) {
        pageRequest(page);
        if (view == WarningView.REVISIONS && id == null) throw new BadRequestException("Warning id is required for revisions");
        if (view == WarningView.ACTIVE) {
            var active = active(user);
            var currentProposals = proposals.current(user, LocalDate.now(DateTimes.USER_ZONE), active);
            return new WarningReadResponse(active.stream().map(this::current).toList(), 0, false, hasHistory(user),
                currentProposals.bloodPressure(), currentProposals.weight());
        }
        var result = view == WarningView.HISTORY ? history(user, page) : revisions(user, id, page);
        return new WarningReadResponse(result.items(), result.page(), result.hasMore(), hasHistory(user), null, null);
    }

    public WarningResponse write(User user, WarningWriteRequest request) {
        if (request.create() != null) return create(user, request.create());
        if (request.update() != null) return update(user, request.id(), request.update());
        return resolve(user, request.id(), request.resolve());
    }

    @Transactional(readOnly = true)
    public WarningOverview overview(User user) {
        return new WarningOverview(active(user).stream().map(this::current).toList(), hasHistory(user));
    }

    private List<CoachWarning> active(User user) {
        return warnings.findByUserAndStatusOrderByTypeAsc(user, CoachWarningStatus.ACTIVE);
    }

    private boolean hasHistory(User user) {
        return warnings.findByUserAndStatusOrderByUpdatedAtDescIdDesc(user, CoachWarningStatus.RESOLVED, PageRequest.of(0, 1)).hasContent();
    }

    @Transactional(readOnly = true)
    public WarningPage history(User user, int page) {
        var result = warnings.findByUserAndStatusOrderByUpdatedAtDescIdDesc(user, CoachWarningStatus.RESOLVED, pageRequest(page));
        return new WarningPage(result.map(this::current).toList(), page, result.hasNext());
    }

    @Transactional(readOnly = true)
    public WarningPage revisions(User user, Long id, int page) {
        owned(user, id);
        var result = revisions.findByWarningIdOrderByVersionDesc(id, pageRequest(page));
        return new WarningPage(result.map(revision -> decode(revision.getSnapshot())).toList(), page, result.hasNext());
    }

    public WarningResponse create(User user, CreateWarningRequest request) {
        requireStandaloneType(request.type());
        return create(user, request, progress(request.content(), null, 0, true));
    }

    WarningResponse create(User user, CreateWarningRequest request, WarningProgress progress) {
        lock(user);
        String payload = encode(request);
        var existing = warnings.findByUserAndRequestKey(user, request.requestKey().toString());
        if (existing.isPresent()) {
            if (!existing.get().getCreatePayload().equals(payload)) throw conflict("Request key already used for different warning values");
            return current(existing.get());
        }
        if (progress.goalStatus() == WarningGoalStatus.MET) throw new BadRequestException("A new warning must have an unmet or unknown goal");
        validateNewWarning(user, request.type(), request.content().metricsReview());
        if (warnings.existsByUserAndTypeAndStatus(user, request.type(), CoachWarningStatus.ACTIVE)) throw conflict("This warning type is already active; retrieve and update it");
        CoachWarning warning = new CoachWarning();
        warning.setUser(user);
        warning.setType(request.type());
        warning.setStatus(CoachWarningStatus.ACTIVE);
        warning.setRequestKey(request.requestKey().toString());
        warning.setCreatePayload(payload);
        warning.setCreatedAt(Instant.now());
        apply(warning, request.content());
        return save(warning, progress);
    }

    void validateNewWarning(User user, CoachWarningType type, WarningMetricReview metrics) {
        creationEligibility.validate(user, type, metrics);
    }

    public WarningResponse update(User user, Long id, UpdateWarningRequest request) {
        lock(user);
        CoachWarning warning = editable(user, id, request.version());
        requireStandaloneType(warning.getType());
        WarningProgress progress = progress(request.content(), current(warning).progress(), warning.getVersion() + 1, false);
        apply(warning, request.content());
        applyOutcome(warning, progress);
        warning.setVersion(warning.getVersion() + 1);
        return save(warning, progress);
    }

    public WarningResponse resolve(User user, Long id, ResolveWarningRequest request) {
        lock(user);
        CoachWarning warning = editable(user, id, request.version());
        requireStandaloneType(warning.getType());
        var old = current(warning);
        var content = new WarningContent(request.metricsReview().shortStatus(), old.content().evidence(), old.content().action(),
            warning.getOnsetDate(), request.reviewedDate(), request.metricsReview());
        var progress = progress(content, old.progress(), warning.getVersion() + 1, false);
        if (progress.goalStatus() != WarningGoalStatus.MET) throw new BadRequestException("Only complete, met warning goals may resolve a warning");
        apply(warning, content);
        applyOutcome(warning, progress);
        warning.setResolutionRationale(request.rationale());
        warning.setVersion(warning.getVersion() + 1);
        return save(warning, progress);
    }

    WarningResponse reviewDaily(User user, Long id, long version, WarningContent content, WarningProgress progress) {
        lock(user);
        CoachWarning warning = editable(user, id, version);
        apply(warning, content);
        applyOutcome(warning, progress);
        warning.setVersion(warning.getVersion() + 1);
        return save(warning, progress);
    }

    private void applyOutcome(CoachWarning warning, WarningProgress progress) {
        if (progress.goalStatus() == WarningGoalStatus.MET) {
            warning.setStatus(CoachWarningStatus.RESOLVED);
            warning.setResolutionRationale(progress.metricsReview().shortStatus());
            warning.setResolvedAt(Instant.now());
        }
    }

    private WarningProgress progress(WarningContent content, WarningProgress previous, long version, boolean initial) {
        var metrics = content.metricsReview();
        var status = metricEvaluator.evaluate(metrics, content.reviewedDate(), previous == null ? null : previous.metricsReview());
        var direction = status == WarningGoalStatus.MET ? WarningDirection.RESOLVED
            : status == WarningGoalStatus.UNKNOWN ? WarningDirection.INSUFFICIENT_EVIDENCE : WarningDirection.UNCHANGED;
        return new WarningProgress(direction, metrics.shortStatus(), content.evidence(), content.action(),
            "Meet all recorded metric goals", status.toString(), metrics.windowEnd().minusDays(metrics.windowDays() - 1),
            metrics.windowEnd(), null, null, metrics.definitionChangeReason(),
            status == WarningGoalStatus.MET ? metrics.shortStatus() : null, content.reviewedDate(), version, initial, metrics, status, java.time.Instant.now());
    }

    @Transactional(readOnly = true)
    public WarningResponse current(User user, Long id) {
        return current(owned(user, id));
    }

    private void requireStandaloneType(CoachWarningType type) {
        if (type.reflectionManaged())
            throw new BadRequestException("Review this warning in a confirmed reflection");
    }

    private void lock(User user) {
        entityManager.find(User.class, user.getId(), LockModeType.PESSIMISTIC_WRITE);
    }

    private CoachWarning owned(User user, Long id) {
        return warnings.findByUserAndId(user, id).orElseThrow(() -> new NotFoundException("Coach warning not found"));
    }

    private CoachWarning editable(User user, Long id, long version) {
        CoachWarning warning = owned(user, id);
        if (warning.getVersion() != version || warning.getStatus() != CoachWarningStatus.ACTIVE) throw conflict("Warning changed or resolved; retrieve current warnings before reviewing again");
        return warning;
    }

    private void apply(CoachWarning warning, WarningContent content) {
        validateReview(warning, content.reviewedDate());
        if (content.onsetDate() != null && content.onsetDate().isAfter(content.reviewedDate())) throw new BadRequestException("Onset must not follow the review date");
        warning.setExplanation(content.explanation());
        warning.setEvidence(content.evidence());
        warning.setAction(content.action());
        warning.setOnsetDate(content.onsetDate());
        warning.setReviewedDate(content.reviewedDate());
    }

    private void validateReview(CoachWarning warning, LocalDate date) {
        if (!date.equals(LocalDate.now(com.jllado.weightcontrol.util.DateTimes.USER_ZONE)))
            throw new BadRequestException("Warning review date must be today's date in Europe/Madrid");
        if (warning.getReviewedDate() != null && date.isBefore(warning.getReviewedDate())) throw conflict("Review date must not move backwards");
    }

    private WarningResponse current(CoachWarning warning) {
        return decode(revisions.findByWarningIdAndVersion(warning.getId(), warning.getVersion())
            .orElseThrow(() -> new IllegalStateException("Warning revision is missing")).getSnapshot());
    }

    private WarningResponse save(CoachWarning warning, WarningProgress progress) {
        warning.setUpdatedAt(Instant.now());
        warnings.saveAndFlush(warning);
        WarningResponse response = WarningResponse.from(warning, progress);
        CoachWarningRevision revision = new CoachWarningRevision();
        revision.setWarning(warning);
        revision.setVersion(warning.getVersion());
        revision.setSnapshot(encode(response));
        revisions.save(revision);
        return response;
    }

    private PageRequest pageRequest(int page) {
        if (page < 0) throw new BadRequestException("Page must not be negative");
        return PageRequest.of(page, 10);
    }

    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }

    private String encode(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException exception) { throw new IllegalStateException("Cannot serialize warning", exception); }
    }

    private WarningResponse decode(String value) {
        try { return mapper.readValue(value, WarningResponse.class); }
        catch (JsonProcessingException exception) { throw new IllegalStateException("Cannot read warning revision", exception); }
    }
}
