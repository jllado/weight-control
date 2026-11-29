package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.api.dto.CoachDtos.CoachCatalogResponse;
import com.jllado.weightcontrol.api.dto.CoachNoteDtos.CoachNoteActionRequest;
import com.jllado.weightcontrol.api.dto.CoachNoteDtos.CoachNoteResponse;
import com.jllado.weightcontrol.api.dto.CoachDtos.CoachContextResponse;
import com.jllado.weightcontrol.api.dto.CoachDtos.ConfirmedRequest;
import com.jllado.weightcontrol.api.dto.CoachDtos;
import com.jllado.weightcontrol.api.dto.CoachDtos.CoachHealthEntryResponse;
import com.jllado.weightcontrol.api.dto.CoachDtos.HealthEntryType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.CommonDtos.DeletionResponse;
import com.jllado.weightcontrol.api.dto.DishRecipeDtos.CoachRecipeRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.CoachWorkoutCreateRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.CoachWorkoutUpdateRequest;
import com.jllado.weightcontrol.api.dto.BackPainEpisodeDtos.BackPainEpisodeResponse;
import com.jllado.weightcontrol.api.dto.BackPainEpisodeDtos.CoachBackPainEpisodeRequest;
import com.jllado.weightcontrol.api.dto.BackPainEpisodeDtos.CoachBackPainEpisodeUpdateRequest;
import com.jllado.weightcontrol.api.dto.BloodPressureDtos.BloodPressureResponse;
import com.jllado.weightcontrol.api.dto.BloodPressureDtos.CoachBloodPressureRequest;
import com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachCoachingPlanRequest;
import com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanResponse;
import com.jllado.weightcontrol.api.dto.FastingPeriodDtos.CoachFastingPeriodRequest;
import com.jllado.weightcontrol.api.dto.FastingPeriodDtos.FastingPeriodResponse;
import com.jllado.weightcontrol.api.dto.HealthConstraintDtos.CoachHealthConstraintRequest;
import com.jllado.weightcontrol.api.dto.HealthConstraintDtos.HealthConstraintResponse;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRatingRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.MealResponse;
import com.jllado.weightcontrol.api.dto.LipidPanelDtos.CoachLipidPanelRequest;
import com.jllado.weightcontrol.api.dto.LipidPanelDtos.LipidPanelResponse;
import com.jllado.weightcontrol.api.dto.MoodDtos.CoachMoodRequest;
import com.jllado.weightcontrol.api.dto.MoodDtos.MoodResponse;
import com.jllado.weightcontrol.api.dto.ProgressPhotoDtos.OpenAiFileResponse;
import com.jllado.weightcontrol.api.dto.ProgressPhotoDtos.ProgressPhotoSetResponse;
import com.jllado.weightcontrol.api.dto.SicknessDtos.CoachSicknessRequest;
import com.jllado.weightcontrol.api.dto.SicknessDtos.SicknessResponse;
import com.jllado.weightcontrol.api.dto.SleepDtos.CoachSleepRequest;
import com.jllado.weightcontrol.api.dto.SleepDtos.SleepResponse;
import com.jllado.weightcontrol.api.dto.WeightDtos.CoachWeightRequest;
import com.jllado.weightcontrol.api.dto.WeightDtos.WeightResponse;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.SaveWorkoutAssessmentRequest;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.WorkoutAssessmentContextResponse;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.WorkoutAssessmentResponse;
import com.jllado.weightcontrol.domain.CoachDomain;
import com.jllado.weightcontrol.domain.MealType;
import com.jllado.weightcontrol.domain.ProgressPhotoSide;
import com.jllado.weightcontrol.security.CurrentUserService;
import com.jllado.weightcontrol.service.GptActionNotificationService;
import com.jllado.weightcontrol.service.CoachMealCreateService;
import com.jllado.weightcontrol.service.CoachMealPreviewService;
import com.jllado.weightcontrol.api.dto.CoachMealReviewRequest;
import com.jllado.weightcontrol.service.CoachingPlanService;
import com.jllado.weightcontrol.service.CoachNoteService;
import com.jllado.weightcontrol.service.CoachActionTiming;
import com.jllado.weightcontrol.service.BackPainEpisodeService;
import com.jllado.weightcontrol.service.BloodPressureService;
import com.jllado.weightcontrol.service.FastingPeriodService;
import com.jllado.weightcontrol.service.HealthDataContextService;
import com.jllado.weightcontrol.service.HealthConstraintService;
import com.jllado.weightcontrol.service.MealService;
import com.jllado.weightcontrol.service.MealRatingService;
import com.jllado.weightcontrol.service.WorkoutRatingRules;
import com.jllado.weightcontrol.service.DishRecipeService;
import com.jllado.weightcontrol.service.PersonalRecordMutationService;
import com.jllado.weightcontrol.service.ProgressPhotoService;
import com.jllado.weightcontrol.service.LipidPanelService;
import com.jllado.weightcontrol.service.MoodService;
import com.jllado.weightcontrol.service.SicknessService;
import com.jllado.weightcontrol.service.SleepService;
import com.jllado.weightcontrol.service.WeightService;
import com.jllado.weightcontrol.service.BadRequestException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import com.jllado.weightcontrol.service.WorkoutAssessmentService;
import com.jllado.weightcontrol.service.WorkoutService;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chatgpt-actions/coach")
public class ChatGptCoachActionController {

    private final HealthDataContextService healthDataContextService;
    private final HealthConstraintService healthConstraintService;
    private final CoachingPlanService coachingPlanService;
    private final CoachNoteService coachNoteService;
    private final MealService mealService;
    private final DishRecipeService dishRecipeService;
    private final PersonalRecordMutationService personalRecordMutationService;
    private final FastingPeriodService fastingPeriodService;
    private final WorkoutAssessmentService workoutAssessmentService;
    private final WorkoutService workoutService;
    private final ProgressPhotoService progressPhotoService;
    private final WeightService weightService;
    private final BloodPressureService bloodPressureService;
    private final MoodService moodService;
    private final SleepService sleepService;
    private final BackPainEpisodeService backPainEpisodeService;
    private final SicknessService sicknessService;
    private final LipidPanelService lipidPanelService;
    private final ObjectMapper objectMapper;
    private final CurrentUserService currentUserService;
    private final GptActionNotificationService actionNotifications;
    private final CoachMealCreateService mealCreates;
    private final CoachMealPreviewService mealPreviews;
    private final Validator validator;
    private final com.jllado.weightcontrol.service.RoutineService routineService;

    public ChatGptCoachActionController(
        HealthDataContextService healthDataContextService,
        HealthConstraintService healthConstraintService,
        CoachingPlanService coachingPlanService,
        CoachNoteService coachNoteService,
        MealService mealService,
        DishRecipeService dishRecipeService,
        PersonalRecordMutationService personalRecordMutationService,
        FastingPeriodService fastingPeriodService,
        WorkoutAssessmentService workoutAssessmentService,
        WorkoutService workoutService,
        ProgressPhotoService progressPhotoService,
        WeightService weightService,
        BloodPressureService bloodPressureService,
        MoodService moodService,
        SleepService sleepService,
        BackPainEpisodeService backPainEpisodeService,
        SicknessService sicknessService,
        LipidPanelService lipidPanelService,
        ObjectMapper objectMapper,
        CurrentUserService currentUserService,
        GptActionNotificationService actionNotifications,
        CoachMealCreateService mealCreates,
        CoachMealPreviewService mealPreviews,
        Validator validator,
        com.jllado.weightcontrol.service.RoutineService routineService
    ) {
        this.healthDataContextService = healthDataContextService;
        this.healthConstraintService = healthConstraintService;
        this.coachingPlanService = coachingPlanService;
        this.coachNoteService = coachNoteService;
        this.mealService = mealService;
        this.dishRecipeService = dishRecipeService;
        this.personalRecordMutationService = personalRecordMutationService;
        this.fastingPeriodService = fastingPeriodService;
        this.workoutAssessmentService = workoutAssessmentService;
        this.workoutService = workoutService;
        this.progressPhotoService = progressPhotoService;
        this.weightService = weightService;
        this.bloodPressureService = bloodPressureService;
        this.moodService = moodService;
        this.sleepService = sleepService;
        this.backPainEpisodeService = backPainEpisodeService;
        this.sicknessService = sicknessService;
        this.lipidPanelService = lipidPanelService;
        this.objectMapper = objectMapper;
        this.currentUserService = currentUserService;
        this.actionNotifications = actionNotifications;
        this.mealCreates = mealCreates;
        this.mealPreviews = mealPreviews;
        this.validator = validator;
        this.routineService = routineService;
    }

    @GetMapping("/catalog")
    public CoachCatalogResponse getCoachCatalog() {
        return healthDataContextService.getCoachCatalog(currentUserService.requireUser());
    }

    @GetMapping("/context")
    public CoachContextResponse getHealthContext(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @RequestParam Set<CoachDomain> domains,
        @RequestParam(defaultValue = "0") int recordsPage,
        @RequestParam(defaultValue = "25") int recordsPageSize,
        @RequestParam(required = false) String foodQuery,
        @RequestParam(defaultValue = "false") boolean includeMealPreparation
    ) {
        return healthDataContextService.getHealthContext(
            currentUserService.requireUser(),
            from,
            to,
            domains,
            recordsPage,
            recordsPageSize,
            foodQuery,
            includeMealPreparation
        );
    }

    @GetMapping("/health-constraints")
    public List<HealthConstraintResponse> getHealthConstraints() {
        return healthConstraintService.findAll(currentUserService.requireUser()).stream()
            .map(HealthConstraintResponse::from)
            .toList();
    }

    @PostMapping("/health-constraints")
    public HealthConstraintResponse createHealthConstraint(
        @Valid @RequestBody CoachHealthConstraintRequest request
    ) {
        return actionNotifications.execute(currentUserService.requireUser(), "Health constraint saved", "/settings", () -> HealthConstraintResponse.from(
            healthConstraintService.createConfirmed(currentUserService.requireUser(), request)
        ));
    }

    @PutMapping("/health-constraints/{id}")
    public HealthConstraintResponse updateHealthConstraint(
        @PathVariable Long id,
        @Valid @RequestBody CoachHealthConstraintRequest request
    ) {
        return actionNotifications.execute(currentUserService.requireUser(), "Health constraint updated", "/settings", () -> HealthConstraintResponse.from(
            healthConstraintService.updateConfirmed(currentUserService.requireUser(), id, request)
        ));
    }

    @GetMapping(value = "/active-plan", params = "target!=WORKOUT")
    public ResponseEntity<CoachingPlanResponse> getActivePlan() {
        return coachingPlanService.find(currentUserService.requireUser())
            .map(CoachingPlanResponse::from)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping(value = "/active-plan", params = "target!=WORKOUT")
    public CoachingPlanResponse updateActivePlan(@Valid @RequestBody CoachCoachingPlanRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Coaching plan updated", "/plan", () -> CoachingPlanResponse.from(
            coachingPlanService.replaceConfirmed(currentUserService.requireUser(), request)
        ));
    }

    @PostMapping("/coach-notes")
    public CoachNoteResponse createCoachNote(@Valid @RequestBody CoachNoteActionRequest request) {
        if (!request.confirmed()) throw new BadRequestException("Coach actions require confirmation");
        return actionNotifications.execute(currentUserService.requireUser(), "Coach note saved", "/coach-notes", () ->
            CoachNoteResponse.from(coachNoteService.create(currentUserService.requireUser(), request.note()))
        );
    }

    @GetMapping(value = "/meals", params = "!requestKey")
    public List<MealResponse> getMeals(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        healthDataContextService.validateCoachDateRange(from, to);
        return mealService.findBetween(currentUserService.requireUser(), from, to).stream()
            .map(MealResponse::from)
            .toList();
    }

    @GetMapping(value = "/meals", params = "requestKey")
    public List<MealResponse> getMeals(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @RequestParam UUID requestKey
    ) {
        healthDataContextService.validateCoachDateRange(from, to);
        return mealCreates.findByRequestKey(currentUserService.requireUser(), from, to, requestKey);
    }

    @PostMapping("/meals/review")
    public Object reviewMeals(@Valid @RequestBody CoachMealReviewRequest review) {
        if (review.draft() != null) return mealPreviews.prepare(currentUserService.requireUser(), review.draft());
        if (review.pendingPreview() != null) return mealPreviews.recover(currentUserService.requireUser(), review.pendingPreview());
        if (review.discardPreviewId() != null) {
            return new CoachMealReviewRequest.DiscardResponse(mealPreviews.discard(currentUserService.requireUser(), review.discardPreviewId()));
        }
        return review.requestKey() == null ? getMeals(review.from(), review.to()) : getMeals(review.from(), review.to(), review.requestKey());
    }

    @PostMapping(value = "/meals", params = "previewId")
    public MealResponse confirmMealPreview(@RequestParam UUID previewId, @Valid @RequestBody ConfirmedRequest consent) {
        var user = currentUserService.requireUser();
        return CoachActionTiming.time("createMeal", "request", () -> actionNotifications.executeIfCreatedWithResult(
            user, (MealResponse meal) -> mealLabel(meal.mealType()) + " saved", meal -> dashboardUrl("calories", meal.date()),
            () -> mealPreviews.confirm(user, previewId, consent.confirmed())
        ));
    }

    @PostMapping(value = "/meals", params = "!previewId")
    public MealResponse createMeal(@Valid @RequestBody CoachMealRequest request) {
        var user = currentUserService.requireUser();
        return CoachActionTiming.time("createMeal", "request", () -> actionNotifications.executeIfCreated(
            user, mealLabel(request.mealType()) + " saved", dashboardUrl("calories", request.date()),
            () -> mealCreates.create(user, request)
        ));
    }

    @PutMapping(value = "/meals/{id}", params = "target!=RATING")
    public MealResponse updateMeal(@PathVariable Long id, @Valid @RequestBody CoachMealRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, mealLabel(request.mealType()) + " updated", dashboardUrl("calories", request.date()),
            () -> MealResponse.from(personalRecordMutationService.updateConfirmedMeal(user, id, request))
        );
    }

    @PutMapping(value = "/meals/{id}", params = "target=RATING")
    public MealResponse rateMeal(@PathVariable Long id, @Valid @RequestBody CoachMealRatingRequest request) {
        return MealResponse.from(mealService.rateConfirmed(currentUserService.requireUser(), id, request));
    }

    @PostMapping("/meals/{id}/delete")
    public DeletionResponse deleteMeal(@PathVariable Long id, @Valid @RequestBody ConfirmedRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Meal deleted", dashboardUrl("calories", mealService.findForUser(user, id).getMealDate()), () -> {
            personalRecordMutationService.deleteConfirmedMeal(user, id, request.confirmed());
            return new DeletionResponse(true);
        });
    }

    @GetMapping("/fasting-periods")
    public List<FastingPeriodResponse> getFastingPeriods(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        healthDataContextService.validateCoachDateRange(from, to);
        return fastingPeriodService.findBetween(currentUserService.requireUser(), from, to).stream()
            .map(FastingPeriodResponse::from)
            .toList();
    }

    @PostMapping("/fasting-periods")
    public FastingPeriodResponse createFastingPeriod(@Valid @RequestBody CoachFastingPeriodRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Fasting period saved", dashboardUrl("calories", DateTimes.toLocalDate(request.startTime())), () -> FastingPeriodResponse.from(
            personalRecordMutationService.createConfirmedFastingPeriod(currentUserService.requireUser(), request).result()
        ));
    }

    @PutMapping("/fasting-periods/{id}")
    public FastingPeriodResponse updateFastingPeriod(
        @PathVariable Long id,
        @Valid @RequestBody CoachFastingPeriodRequest request
    ) {
        return actionNotifications.execute(currentUserService.requireUser(), "Fasting period updated", dashboardUrl("calories", DateTimes.toLocalDate(request.startTime())), () -> FastingPeriodResponse.from(
            personalRecordMutationService.updateConfirmedFastingPeriod(currentUserService.requireUser(), id, request)
        ));
    }

    @PostMapping("/fasting-periods/{id}/delete")
    public DeletionResponse deleteFastingPeriod(@PathVariable Long id, @Valid @RequestBody ConfirmedRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Fasting period deleted", dashboardUrl("calories", DateTimes.toLocalDate(fastingPeriodService.findForUser(user, id).getStartTime())), () -> {
            personalRecordMutationService.deleteConfirmedFastingPeriod(currentUserService.requireUser(), id, request.confirmed());
            return new DeletionResponse(true);
        });
    }

    @GetMapping("/workouts/{workoutDate}/assessment-context")
    public WorkoutAssessmentContextResponse getWorkoutAssessmentContext(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workoutDate,
        @RequestParam(required = false) String sessionReference
    ) {
        return workoutAssessmentService.getContext(currentUserService.requireUser(), workoutDate, sessionReference);
    }

    @PutMapping("/workouts/{workoutDate}/assessment")
    public WorkoutAssessmentResponse saveWorkoutAssessment(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workoutDate,
        @RequestParam(required = false) String sessionReference,
        @Valid @RequestBody SaveWorkoutAssessmentRequest request
    ) {
        return workoutAssessmentService.save(currentUserService.requireUser(), workoutDate, sessionReference, request);
    }

    @GetMapping("/rating-rules")
    public CoachDtos.RatingRulesResponse getRatingRules() {
        return new CoachDtos.RatingRulesResponse(MealRatingService.RULES, WorkoutRatingRules.DESCRIPTION);
    }

    @GetMapping("/progress-photos")
    public List<ProgressPhotoSetResponse> listProgressPhotos() {
        return progressPhotoService.findAll(currentUserService.requireUser());
    }

    @GetMapping("/progress-photos/{photoSetId}/files")
    public OpenAiFileResponse getProgressPhotoFiles(
        @PathVariable Long photoSetId,
        @RequestParam Set<ProgressPhotoSide> sides
    ) {
        return progressPhotoService.getFiles(currentUserService.requireUser(), photoSetId, sides);
    }

    @GetMapping("/weights")
    public List<WeightResponse> getWeights(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        var user = currentUserService.requireUser();
        return weightService.findBetween(user, from, to).stream()
            .map(weight -> WeightResponse.from(weight, null, null, null, weightService.getPerformanceWeek(user, weight)))
            .toList();
    }

    @PostMapping("/weights")
    public WeightResponse createWeight(@Valid @RequestBody CoachWeightRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Weight saved", dashboardUrl("body", DateTimes.toLocalDate(request.date()), "weight"), () -> {
            var result = personalRecordMutationService.createWeight(user, request.weightRequest()).result();
            return WeightResponse.from(result, null, null, null, weightService.getPerformanceWeek(user, result));
        });
    }

    @PutMapping("/weights/{id}")
    public WeightResponse updateWeight(@PathVariable Long id, @Valid @RequestBody CoachWeightRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Weight updated", dashboardUrl("body", DateTimes.toLocalDate(request.date()), "weight"), () -> {
            var result = personalRecordMutationService.updateWeight(user, id, request.weightRequest()).result();
            return WeightResponse.from(result, null, null, null, weightService.getPerformanceWeek(user, result));
        });
    }

    @GetMapping("/blood-pressures")
    public List<BloodPressureResponse> getBloodPressures(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return bloodPressureService.findBetween(currentUserService.requireUser(), from, to).stream().map(BloodPressureResponse::from).toList();
    }

    @PostMapping("/blood-pressures")
    public BloodPressureResponse createBloodPressure(@Valid @RequestBody CoachBloodPressureRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Blood pressure saved", dashboardUrl("body", DateTimes.toLocalDate(request.date()), "blood-pressure"),
            () -> BloodPressureResponse.from(personalRecordMutationService.createBloodPressure(currentUserService.requireUser(), request.bloodPressure()).result())
        );
    }

    @PutMapping("/blood-pressures/{id}")
    public BloodPressureResponse updateBloodPressure(@PathVariable Long id, @Valid @RequestBody CoachBloodPressureRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Blood pressure updated", dashboardUrl("body", DateTimes.toLocalDate(request.date()), "blood-pressure"),
            () -> BloodPressureResponse.from(personalRecordMutationService.updateBloodPressure(currentUserService.requireUser(), id, request.bloodPressure()).result())
        );
    }

    @GetMapping("/moods")
    public List<MoodResponse> getMoods(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return moodService.findBetween(currentUserService.requireUser(), from, to).stream().map(MoodResponse::from).toList();
    }

    @PostMapping("/moods")
    public MoodResponse createMood(@Valid @RequestBody CoachMoodRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Mood saved", dashboardUrl("mood", request.date()),
            () -> MoodResponse.from(personalRecordMutationService.createMood(currentUserService.requireUser(), request.mood()).result())
        );
    }

    @PutMapping("/moods/{id}")
    public MoodResponse updateMood(@PathVariable Long id, @Valid @RequestBody CoachMoodRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Mood updated", dashboardUrl("mood", request.date()),
            () -> MoodResponse.from(personalRecordMutationService.updateMood(currentUserService.requireUser(), id, request.mood()).result())
        );
    }

    @GetMapping("/sleeps")
    public List<SleepResponse> getSleeps(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return sleepService.findBetween(currentUserService.requireUser(), from, to).stream().map(SleepResponse::from).toList();
    }

    @PostMapping("/sleeps")
    public SleepResponse createSleep(@Valid @RequestBody CoachSleepRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Sleep saved", dashboardUrl("sleep", request.sleepDate()),
            () -> SleepResponse.from(personalRecordMutationService.createSleep(user, request.sleep()).result())
        );
    }

    @PutMapping("/sleeps/{id}")
    public SleepResponse updateSleep(@PathVariable Long id, @Valid @RequestBody CoachSleepRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Sleep updated", dashboardUrl("sleep", request.sleepDate()),
            () -> SleepResponse.from(personalRecordMutationService.updateSleep(user, id, request.sleep()).result())
        );
    }

    @GetMapping("/back-pain-episodes")
    public List<BackPainEpisodeResponse> getBackPainEpisodes(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return backPainEpisodeService.findBetween(currentUserService.requireUser(), from, to).stream().map(BackPainEpisodeResponse::from).toList();
    }

    @PostMapping("/back-pain-episodes")
    public BackPainEpisodeResponse createBackPainEpisode(@Valid @RequestBody CoachBackPainEpisodeRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Back check-in saved", dashboardUrl("back", request.date()),
            () -> BackPainEpisodeResponse.from(backPainEpisodeService.create(currentUserService.requireUser(), request.episode()))
        );
    }

    @PutMapping("/back-pain-episodes/{id}")
    public BackPainEpisodeResponse updateBackPainEpisode(@PathVariable Long id, @Valid @RequestBody CoachBackPainEpisodeUpdateRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Back check-in updated", dashboardUrl("back", backPainEpisodeService.requireOwned(user, id).getEpisodeDate()),
            () -> BackPainEpisodeResponse.from(backPainEpisodeService.update(currentUserService.requireUser(), id, request.episode()))
        );
    }

    @GetMapping("/sicknesses")
    public List<SicknessResponse> getSicknesses(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return sicknessService.findBetween(currentUserService.requireUser(), from, to).stream().map(SicknessResponse::from).toList();
    }

    @PostMapping("/sicknesses")
    public SicknessResponse createSickness(@Valid @RequestBody CoachSicknessRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Sickness saved", "/sicknesses",
            () -> SicknessResponse.from(sicknessService.create(currentUserService.requireUser(), request.sickness()))
        );
    }

    @PutMapping("/sicknesses/{id}")
    public SicknessResponse updateSickness(@PathVariable Long id, @Valid @RequestBody CoachSicknessRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Sickness updated", "/sicknesses",
            () -> SicknessResponse.from(sicknessService.update(currentUserService.requireUser(), id, request.sickness()))
        );
    }

    @GetMapping("/lipid-panels")
    public List<LipidPanelResponse> getLipidPanels(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        healthDataContextService.validateCoachDateRange(from, to);
        return lipidPanelService.findBetween(currentUserService.requireUser(), from, to).stream().map(LipidPanelResponse::from).toList();
    }

    @PostMapping("/lipid-panels")
    public LipidPanelResponse createLipidPanel(@Valid @RequestBody CoachLipidPanelRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Lipid panel saved", dashboardUrl("body", request.date(), "lipids"),
            () -> LipidPanelResponse.from(personalRecordMutationService.createLipidPanel(currentUserService.requireUser(), request.lipidPanel()).result())
        );
    }

    @PutMapping("/lipid-panels/{id}")
    public LipidPanelResponse updateLipidPanel(@PathVariable Long id, @Valid @RequestBody CoachLipidPanelRequest request) {
        return actionNotifications.execute(currentUserService.requireUser(), "Lipid panel updated", dashboardUrl("body", request.date(), "lipids"),
            () -> LipidPanelResponse.from(personalRecordMutationService.updateLipidPanel(currentUserService.requireUser(), id, request.lipidPanel()).result())
        );
    }

    @GetMapping("/health-entries/{entryType}")
    public List<CoachHealthEntryResponse> getHealthEntries(
        @PathVariable("entryType") HealthEntryType type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        if (type != HealthEntryType.DISH_RECIPE) {
            if (from == null || to == null) throw new BadRequestException("A date range is required for this health entry type");
            healthDataContextService.validateCoachDateRange(from, to);
        }
        var user = currentUserService.requireUser();
        return switch (type) {
            case WEIGHT -> weightService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, WeightResponse.from(entry, null, null, null, weightService.getPerformanceWeek(user, entry)))).toList();
            case BLOOD_PRESSURE -> bloodPressureService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, BloodPressureResponse.from(entry))).toList();
            case MOOD -> moodService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, MoodResponse.from(entry))).toList();
            case SLEEP -> sleepService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, SleepResponse.from(entry))).toList();
            case BACK_PAIN_EPISODE -> backPainEpisodeService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, BackPainEpisodeResponse.from(entry))).toList();
            case SICKNESS -> sicknessService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, SicknessResponse.from(entry))).toList();
            case LIPID_PANEL -> lipidPanelService.findBetween(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, LipidPanelResponse.from(entry))).toList();
            case DISH_RECIPE -> dishRecipeService.findAll(user).stream().map(entry -> new CoachHealthEntryResponse(type, entry)).toList();
            case ROUTINE -> healthDataContextService.getCoachRoutines(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, entry)).toList();
            case WORKOUT -> workoutService.findCoachEntries(user, from, to).stream().map(entry -> new CoachHealthEntryResponse(type, entry)).toList();
        };
    }

    @PostMapping("/health-entries/{entryType}")
    public CoachHealthEntryResponse createHealthEntry(@PathVariable("entryType") HealthEntryType type, @RequestBody JsonNode request) {
        requireConfirmation(request);
        return new CoachHealthEntryResponse(type, createEntry(type, request));
    }

    @PutMapping("/health-entries/{entryType}/{id}")
    public CoachHealthEntryResponse updateHealthEntry(@PathVariable("entryType") HealthEntryType type, @PathVariable Long id, @RequestBody JsonNode request) {
        requireConfirmation(request);
        return new CoachHealthEntryResponse(type, updateEntry(type, id, request));
    }

    private String mealLabel(MealType type) {
        return switch (type) {
            case BREAKFAST -> "Breakfast";
            case LUNCH -> "Lunch";
            case DINNER -> "Dinner";
            case SNACK -> "Snack";
        };
    }

    private static String dashboardUrl(String tab, LocalDate date) {
        return "/?tab=" + tab + "&date=" + date;
    }

    private static String dashboardUrl(String tab, LocalDate date, String metric) {
        return "/?tab=" + tab + "&date=" + date + "&metric=" + metric;
    }

    private Object createEntry(HealthEntryType type, JsonNode request) {
        return switch (type) {
            case WEIGHT -> createWeight(read(request, CoachWeightRequest.class));
            case BLOOD_PRESSURE -> createBloodPressure(read(request, CoachBloodPressureRequest.class));
            case MOOD -> createMood(read(request, CoachMoodRequest.class));
            case SLEEP -> createSleep(read(request, CoachSleepRequest.class));
            case BACK_PAIN_EPISODE -> createBackPainEpisode(read(request, CoachBackPainEpisodeRequest.class));
            case SICKNESS -> createSickness(read(request, CoachSicknessRequest.class));
            case LIPID_PANEL -> createLipidPanel(read(request, CoachLipidPanelRequest.class));
            case DISH_RECIPE -> createDishRecipe(read(request, CoachRecipeRequest.class));
            case ROUTINE -> completeRoutine(read(request, CoachDtos.CoachRoutineCheckinRequest.class));
            case WORKOUT -> createWorkout(read(request, CoachWorkoutCreateRequest.class));
        };
    }

    private Object updateEntry(HealthEntryType type, Long id, JsonNode request) {
        return switch (type) {
            case WEIGHT -> updateWeight(id, read(request, CoachWeightRequest.class));
            case BLOOD_PRESSURE -> updateBloodPressure(id, read(request, CoachBloodPressureRequest.class));
            case MOOD -> updateMood(id, read(request, CoachMoodRequest.class));
            case SLEEP -> updateSleep(id, read(request, CoachSleepRequest.class));
            case BACK_PAIN_EPISODE -> updateBackPainEpisode(id, read(request, CoachBackPainEpisodeUpdateRequest.class));
            case SICKNESS -> updateSickness(id, read(request, CoachSicknessRequest.class));
            case LIPID_PANEL -> updateLipidPanel(id, read(request, CoachLipidPanelRequest.class));
            case DISH_RECIPE -> updateDishRecipe(id, read(request, CoachRecipeRequest.class));
            case ROUTINE -> throw new BadRequestException("Coach supports routine completion only; routine edits and undo are available in the app");
            case WORKOUT -> updateWorkout(id, read(request, CoachWorkoutUpdateRequest.class));
        };
    }

    private Object completeRoutine(CoachDtos.CoachRoutineCheckinRequest request) {
        var user = currentUserService.requireUser();
        var routine = routineService.requireOwned(user, request.routineId());
        if (request.date().isAfter(LocalDate.now(com.jllado.weightcontrol.util.DateTimes.USER_ZONE))
            || request.date().isBefore(com.jllado.weightcontrol.util.DateTimes.toLocalDate(routine.getStartDate()))) {
            throw new BadRequestException("Routine completion date must be between its start date and today in Europe/Madrid");
        }
        return actionNotifications.executeIfCreated(user, "Routine completed", dashboardUrl("routines", request.date()), () -> {
            var result = personalRecordMutationService.checkinRoutine(user, request.routineId(), com.jllado.weightcontrol.util.DateTimes.startOfDay(request.date()));
            personalRecordMutationService.refreshRoutineDashboard(user, com.jllado.weightcontrol.util.DateTimes.startOfDay(request.date()));
            boolean changed = result.checkin() != null;
            return new GptActionNotificationService.CreatedResult<>(
                new CoachDtos.CoachRoutineCheckinResponse(routine.getId(), request.date(), routine.getCadence(), true, changed), changed);
        });
    }

    private Object createDishRecipe(CoachRecipeRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Dish saved", "/calories?tab=dishes",
            () -> dishRecipeService.createCoach(user, request));
    }

    private Object updateDishRecipe(Long id, CoachRecipeRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Dish updated", "/calories?tab=dishes",
            () -> dishRecipeService.updateCoach(user, id, request));
    }

    private Object createWorkout(CoachWorkoutCreateRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.executeIfCreated(user, "Workout saved", "/workouts?tab=diary", () -> {
            var outcome = personalRecordMutationService.createCoachWorkout(user, request.workout());
            return new GptActionNotificationService.CreatedResult<>(workoutService.coachEntry(user, outcome.workout()), outcome.created());
        });
    }

    private Object updateWorkout(Long id, CoachWorkoutUpdateRequest request) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Workout updated", "/workouts?tab=diary", () -> {
            var outcome = personalRecordMutationService.updateCoachWorkout(user, id, request.updateToken(), request.workout());
            return workoutService.coachEntry(user, outcome.result());
        });
    }

    private <T> T read(JsonNode request, Class<T> type) {
        T value;
        try {
            value = objectMapper.convertValue(request, type);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("Invalid Coach action request");
        }
        var violations = validator.validate(value);
        if (!violations.isEmpty()) {
            throw new BadRequestException(violations.iterator().next().getMessage());
        }
        return value;
    }

    private void requireConfirmation(JsonNode request) {
        if (!request.path("confirmed").asBoolean()) {
            throw new BadRequestException("Explicit confirmation is required");
        }
    }
}
