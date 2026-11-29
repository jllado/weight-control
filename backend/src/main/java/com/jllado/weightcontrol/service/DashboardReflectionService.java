package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionOverviewResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.PagedReflectionOverviewResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionSummaryResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.SaveReflectionRequest;
import com.jllado.weightcontrol.config.AppProperties;
import com.jllado.weightcontrol.domain.DashboardReflection;
import com.jllado.weightcontrol.domain.DailyStatus;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.DailyStatusRepository;
import com.jllado.weightcontrol.repository.DashboardReflectionRepository;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Validator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
@Transactional
public class DashboardReflectionService {

    private static final int OVERVIEW_PAGE_SIZE = 10;

    private final DashboardReflectionRepository reflectionRepository;
    private final DailyStatusRepository dailyStatusRepository;
    private final DailyStatusSnapshotService snapshotService;
    private final DailyWarningReviewService warningReviewService;
    private final HealthDataContextService healthDataContextService;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public DashboardReflectionService(
        DashboardReflectionRepository reflectionRepository,
        DailyStatusRepository dailyStatusRepository,
        DailyStatusSnapshotService snapshotService,
        DailyWarningReviewService warningReviewService,
        HealthDataContextService healthDataContextService,
        AppProperties properties,
        ObjectMapper objectMapper,
        Validator validator
    ) {
        this.reflectionRepository = reflectionRepository;
        this.dailyStatusRepository = dailyStatusRepository;
        this.snapshotService = snapshotService;
        this.warningReviewService = warningReviewService;
        this.healthDataContextService = healthDataContextService;
        this.properties = properties;
        this.validator = validator;
        this.objectMapper = objectMapper.copy().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    public ReflectionOverviewResponse getOverview(User user) {
        LocalDate firstTrackedDate = dailyStatusRepository.findFirstByUserOrderByStatusDateAsc(user)
            .map(DailyStatus::getStatusDate)
            .orElse(null);
        List<ReflectionSummaryResponse> summaries = reflectionRepository.findByUserOrderByReflectionDateDesc(user).stream()
            .map(ReflectionSummaryResponse::from)
            .toList();
        return new ReflectionOverviewResponse(
            firstTrackedDate,
            user.getLastCompletedDashboardDate(),
            !properties.chatGptActions().token().isBlank(),
            summaries
        );
    }

    public PagedReflectionOverviewResponse getPagedOverview(User user, int page) {
        if (page < 0) throw new BadRequestException("Reflection page must be non-negative");
        LocalDate firstTrackedDate = dailyStatusRepository.findFirstByUserOrderByStatusDateAsc(user)
            .map(DailyStatus::getStatusDate)
            .orElse(null);
        var reflectionsPage = reflectionRepository.findByUserOrderByReflectionDateDesc(user, PageRequest.of(page, OVERVIEW_PAGE_SIZE));
        return new PagedReflectionOverviewResponse(
            firstTrackedDate,
            user.getLastCompletedDashboardDate(),
            !properties.chatGptActions().token().isBlank(),
            reflectionsPage.getContent().stream().map(ReflectionSummaryResponse::from).toList(),
            reflectionsPage.getNumber(),
            reflectionsPage.getSize(),
            reflectionsPage.getTotalElements(),
            reflectionsPage.getTotalPages()
        );
    }

    public Optional<DashboardReflection> find(User user, LocalDate reflectionDate) {
        return reflectionRepository.findByUserAndReflectionDate(user, reflectionDate);
    }

    @Transactional(readOnly = true)
    public JsonNode getContext(User user, LocalDate reflectionDate) {
        validateEligibleDate(user, reflectionDate);
        var selected = snapshotService.getReadOnly(user, reflectionDate);
        ObjectNode context = objectMapper.valueToTree(healthDataContextService.getReflectionContext(user, reflectionDate, selected));
        context.set("existingReflection", objectMapper.valueToTree(find(user, reflectionDate).map(ReflectionResponse::from).orElse(null)));
        return context;
    }

    @Transactional(readOnly = true)
    public void validateDraft(User user, LocalDate date, SaveReflectionRequest request) {
        ReflectionDraftValidation.validate(validator, request);
        validateEligibleDate(user, date);
        if (!Boolean.TRUE.equals(request.confirmed())) throw new BadRequestException("The proposed draft requires confirmed=true");
        ReflectionDraftValidation.words("title", request.title(), 6);
        ReflectionDraftValidation.words("summary", request.summary(), 25);
        ReflectionDraftValidation.words("positiveSignals", request.positiveSignals().getFirst(), 15);
        ReflectionDraftValidation.words("watchouts", request.watchouts().getFirst(), 15);
        ReflectionDraftValidation.words("nextActions", request.nextActions().getFirst(), 15);
        if ((healthDataContextService.reflectionPlan(user, date) != null) != (request.planProgressScore() != null))
            throw new BadRequestException("Include the plan score and rationale only when a plan applies to the selected date");
        if (request.planProgressRationale() != null && request.planProgressRationale().length() > 400)
            throw new BadRequestException("planProgressRationale must fit 400 characters in the Coach draft");
        warningReviewService.validateDraft(user, request.warningReview());
    }

    public DashboardReflection save(User user, LocalDate reflectionDate, SaveReflectionRequest request) {
        ReflectionDraftValidation.validate(validator, request);
        // Establish the owner lock before the first consistent read in this save transaction.
        warningReviewService.lockOwner(user);
        validateEligibleDate(user, reflectionDate);
        var warningReview = warningReviewService.reviewLocked(user, request.warningReview(), Boolean.TRUE.equals(request.confirmed()));
        DashboardReflection reflection = reflectionRepository.findByUserAndReflectionDate(user, reflectionDate)
            .orElseGet(() -> {
                DashboardReflection created = new DashboardReflection();
                created.setUser(user);
                return created;
            });
        reflection.setReflectionDate(reflectionDate);
        reflection.setWindowStart(reflectionDate.minusDays(HealthDataContextService.REFLECTION_CONTEXT_DAYS - 1L));
        reflection.setWindowEnd(reflectionDate);
        reflection.setGeneratedAt(Instant.now());
        reflection.setModel("ChatGPT");
        reflection.setTitle(request.title());
        reflection.setSummary(request.summary());
        reflection.setPlanProgressScore(request.planProgressScore());
        reflection.setPlanProgressRationale(request.planProgressRationale());
        reflection.setMealsSummary(request.meals().summary());
        reflection.setMealsNextAction(request.meals().nextAction());
        reflection.setWorkoutsSummary(request.workouts().summary());
        reflection.setWorkoutsNextAction(request.workouts().nextAction());
        reflection.setPositiveSignals(request.positiveSignals());
        reflection.setWatchouts(request.watchouts());
        reflection.setNextActions(request.nextActions());
        reflection.setWarningReview(warningReview);
        return reflectionRepository.save(reflection);
    }

    private void validateEligibleDate(User user, LocalDate reflectionDate) {
        LocalDate firstTrackedDate = dailyStatusRepository.findFirstByUserOrderByStatusDateAsc(user)
            .map(DailyStatus::getStatusDate)
            .orElseThrow(() -> new BadRequestException("No tracked dashboard dates are available"));
        LocalDate lastCompletedDate = user.getLastCompletedDashboardDate();
        if (lastCompletedDate == null || reflectionDate.isBefore(firstTrackedDate) || reflectionDate.isAfter(lastCompletedDate)) {
            throw new BadRequestException("Reflections can only be generated for completed tracked dates");
        }
    }
}
