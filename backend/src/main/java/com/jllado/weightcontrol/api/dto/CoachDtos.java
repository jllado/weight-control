package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ExistingWarningReview;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.NewWarningReview;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.BloodPressureData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.CoachingPlanData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.MoodData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.RecentReflectionData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.SicknessData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.SleepData;
import com.jllado.weightcontrol.api.dto.HealthDataContextDtos.WorkoutExerciseData;
import com.jllado.weightcontrol.api.dto.ProgressPhotoDtos.ProgressPhotoSetResponse;
import com.jllado.weightcontrol.domain.BackPainSeverity;
import com.jllado.weightcontrol.domain.BackRegion;
import com.jllado.weightcontrol.domain.BackSide;
import com.jllado.weightcontrol.domain.CoachDomain;
import com.jllado.weightcontrol.domain.DecisionOutcomeType;
import com.jllado.weightcontrol.domain.HealthConstraintSource;
import com.jllado.weightcontrol.domain.HealthConstraintType;
import com.jllado.weightcontrol.domain.MealSource;
import com.jllado.weightcontrol.domain.MealType;
import com.jllado.weightcontrol.domain.MealDish;
import com.jllado.weightcontrol.domain.MoodPeriod;
import com.jllado.weightcontrol.domain.PersonalRecordDirection;
import com.jllado.weightcontrol.domain.PersonalRecordDomain;
import com.jllado.weightcontrol.domain.PersonalRecordEventKind;
import com.jllado.weightcontrol.domain.PersonalRecordMetric;
import com.jllado.weightcontrol.domain.PersonalRecordUnit;
import com.jllado.weightcontrol.domain.WarningProgress;
import com.jllado.weightcontrol.domain.WarningMetricReview;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.PositiveOrZero;
import com.jllado.weightcontrol.domain.CoachWarningType;
import com.jllado.weightcontrol.domain.CoachWarningStatus;
import com.jllado.weightcontrol.domain.CoachWarning;
import java.time.Instant;
import java.util.UUID;
import jakarta.validation.constraints.AssertTrue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class CoachDtos {

    private CoachDtos() {
    }

    public record RatingRulesResponse(String meal, String workout) {}

    public record CoachCatalogResponse(
        String timezone,
        OffsetDateTime currentLocalDateTime,
        LocalDate lastCompletedDate,
        List<DomainAvailability> domains
    ) {
    }

    public record DomainAvailability(CoachDomain domain, long recordCount, LocalDate firstDate, LocalDate lastDate) {
    }

    public record CoachContextResponse(
        String timezone,
        OffsetDateTime currentLocalDateTime,
        LocalDate from,
        LocalDate to,
        LocalDate lastCompletedDate,
        boolean endDateComplete,
        CoachDataSemantics dataSemantics,
        Map<CoachDomain, Object> data
    ) {
    }

    public record CoachDataSemantics(
        boolean absentRecordsAreUnknown,
        boolean recordedZeroCaloriesAreValid,
        boolean requestedRangeIsInclusive,
        boolean absentBackPainEpisodesMeanNoProblem
    ) {
    }

    public record BodyContext(List<BodyMeasurementData> measurements) {
    }

    public record BodyMeasurementData(
        LocalDate date,
        BigDecimal weightKg,
        BigDecimal fatPercentage,
        BigDecimal fatMassKg,
        BigDecimal muscleMassKg,
        BigDecimal musclePercentage,
        BigDecimal weightChangeKg,
        BigDecimal fatChangeKg,
        BigDecimal muscleChangeKg,
        PerformanceWeekData performanceWeek
    ) {
    }

    public record PerformanceWeekData(LocalDate startDate, LocalDate endDate, BigDecimal routineCompletionPercentage) {
    }

    public record VitalsContext(List<BloodPressureData> bloodPressures, List<LipidPanelData> lipidPanels) {
    }

    public record LipidPanelData(
        LocalDate date,
        Integer totalCholesterol,
        Integer hdlCholesterol,
        Integer ldlCholesterol,
        Integer triglycerides
    ) {
    }

    public record WorkoutPlanContext(PlannedWeek plan) { }
    public record PlannedWeek(LocalDate startDate, LocalDate reviewDate, String notes, List<PlannedDay> days) {
        public static PlannedWeek from(WorkoutDtos.WorkoutPlanResponse plan) {
            return new PlannedWeek(plan.startDate(), plan.reviewDate(), plan.notes(), plan.days().stream().map(day -> new PlannedDay(day.day(), day.rest(), day.note(), day.sessions().stream().map(session -> new PlannedSession(session.name(), session.note(), session.lines().stream().map(line -> new PlannedExercise(line.exerciseName(), line.exerciseDescription(), line.trackingMode(), line.exerciseType(), line.segments(), line.stretchingUnit(), line.supersetGroupId(), line.restSeconds())).toList(), session.saunaSession(), session.saunaRoundsMinutes())).toList())).toList());
        }
    }
    public record PlannedDay(java.time.DayOfWeek day, boolean rest, String note, List<PlannedSession> sessions) {
        @com.fasterxml.jackson.annotation.JsonIgnore public List<PlannedExercise> lines() { return sessions.size() == 1 ? sessions.getFirst().lines() : List.of(); }
    }
    public record PlannedSession(String name, String note, List<PlannedExercise> lines, boolean saunaSession, List<Integer> saunaRoundsMinutes) { }
    public record PlannedExercise(String exerciseName, String exerciseDescription, com.jllado.weightcontrol.domain.ExerciseTrackingMode trackingMode, com.jllado.weightcontrol.domain.ExerciseType exerciseType, List<com.jllado.weightcontrol.domain.WorkoutPlanDay.Segment> segments, com.jllado.weightcontrol.domain.StretchingUnit stretchingUnit, String supersetGroupId, Integer restSeconds) { }

    public record DishesContext(List<SavedDishData> dishes) { }

    public record SavedDishData(String name, BigDecimal servings, List<MealDtos.MealDishRequest> ingredients) {
        public static SavedDishData from(DishRecipeDtos.RecipeResponse recipe) {
            return new SavedDishData(recipe.name(), recipe.servings(), recipe.ingredients());
        }
    }

    public record MealPreparation(String python) {}

    public record FoodsContext(List<NutritionDishData> foods, String query, boolean hasMore, boolean preview,
                               @JsonInclude(JsonInclude.Include.NON_NULL) MealPreparation mealPreparation) {}

    /**
     * Compact nutrition evidence for broad Coach reviews. Detailed meals and fasting periods
     * are intentionally read through their dedicated paged Actions so a 30-day context request
     * remains within the Action response limit.
     */
    public record NutritionContext(List<NutritionDailyTotalData> dailyTotals, NutritionDtos.NutrientTargetsResponse targets,
        List<com.jllado.weightcontrol.api.dto.HealthDataContextDtos.PlannedCalorieTargetData> plannedCalorieTargets,
        int weeklyAverageCalorieMaximum, List<HealthDataContextDtos.PlanningPeriodData> planningWeeks) {
        public NutritionContext(List<NutritionDailyTotalData> dailyTotals) { this(dailyTotals, null, List.of(), 0, List.of()); }
        public NutritionContext(List<NutritionDailyTotalData> dailyTotals, NutritionDtos.NutrientTargetsResponse targets) { this(dailyTotals, targets, List.of(), 0, List.of()); }
    }

    public record NutritionDailyTotalData(
        LocalDate date,
        int calories,
        BigDecimal proteinGrams,
        BigDecimal carbohydrateGrams,
        BigDecimal fatGrams,
        boolean macrosComplete,
        NutritionDtos.NutrientSummary nutrients,
        boolean completed,
        NutritionDtos.MacroTargetsResponse macroTargets) {
        public NutritionDailyTotalData(LocalDate date, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, boolean macrosComplete) {
            this(date, calories, proteinGrams, carbohydrateGrams, fatGrams, macrosComplete, null, false, null);
        }
        public NutritionDailyTotalData(LocalDate date, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, boolean macrosComplete, NutritionDtos.NutrientSummary nutrients) {
            this(date, calories, proteinGrams, carbohydrateGrams, fatGrams, macrosComplete, nutrients, false, null);
        }

    }

    public record NutritionMealData(
        LocalDate date,
        MealType mealType,
        int mealSequence,
        LocalTime mealTime,
        int calories,
        BigDecimal proteinGrams,
        BigDecimal carbohydrateGrams,
        BigDecimal fatGrams,
        String notes,
        MealSource source,
        List<NutritionDishData> dishes,
        Integer durationMinutes
    ) {
    }

    public record NutritionDishData(String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, com.jllado.weightcontrol.domain.DishUnit unit, MealDtos.DishReference reference,
        BigDecimal vitaminDMicrograms,
        BigDecimal omega3Milligrams,
        BigDecimal magnesiumMilligrams,
        String nutrientSource,
        Boolean nutrientsEstimated,
        BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated,
        BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated,
        BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated,
        BigDecimal saltGrams, String saltSource, Boolean saltEstimated,
        BigDecimal saturatedFatGrams, String saturatedFatSource, Boolean saturatedFatEstimated) {
        public NutritionDishData(String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, com.jllado.weightcontrol.domain.DishUnit unit, MealDtos.DishReference reference, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated, BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated, null, null, null, null, null, null);
        }

        public NutritionDishData(String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, com.jllado.weightcontrol.domain.DishUnit unit, MealDtos.DishReference reference) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }

        public static NutritionDishData from(MealDtos.CatalogFoodResponse food) {
            return new NutritionDishData(food.name(), food.calories(), food.proteinGrams(), food.carbohydrateGrams(), food.fatGrams(), food.quantity(), food.fruit(), food.unit(), food.reference(), food.vitaminDMicrograms(), food.omega3Milligrams(), food.magnesiumMilligrams(), food.nutrientSource(), food.nutrientsEstimated(), food.epaDhaMilligrams(), food.epaDhaSource(), food.epaDhaEstimated(), food.alaMilligrams(), food.alaSource(), food.alaEstimated(), food.fiberGrams(), food.fiberSource(), food.fiberEstimated(), food.saltGrams(), food.saltSource(), food.saltEstimated(), food.saturatedFatGrams(), food.saturatedFatSource(), food.saturatedFatEstimated());
        }

        public static NutritionDishData from(MealDish dish) {
            return new NutritionDishData(dish.getName(), dish.getCalories(), dish.getProteinGrams(), dish.getCarbohydrateGrams(), dish.getFatGrams(), dish.getQuantity(), dish.isFruit(), dish.getUnit(), MealDtos.DishReference.from(dish), dish.getVitaminDMicrograms(), dish.getOmega3Milligrams(), dish.getMagnesiumMilligrams(), dish.getNutrientSource(), dish.getNutrientsEstimated(), dish.getEpaDhaMilligrams(), dish.getEpaDhaSource(), dish.getEpaDhaEstimated(), dish.getAlaMilligrams(), dish.getAlaSource(), dish.getAlaEstimated(), dish.getFiberGrams(), dish.getFiberSource(), dish.getFiberEstimated(), dish.getSaltGrams(), dish.getSaltSource(), dish.getSaltEstimated(), dish.getSaturatedFatGrams(), dish.getSaturatedFatSource(), dish.getSaturatedFatEstimated());
        }
    }

    public record NutritionFastingPeriodData(
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        String notes,
        com.jllado.weightcontrol.domain.FastingPeriodSource source
    ) {
    }

    public record TrainingContext(List<CoachWorkoutDayData> days, List<WorkoutExerciseData> exerciseSummaries) {
    }

    public record CoachWorkoutDayData(LocalDate date, List<CoachWorkoutData> sessions, WorkoutAssessmentSummary assessment) {}

    public record CoachWorkoutData(
        String sessionReference,
        LocalDate date,
        String note,
        @com.fasterxml.jackson.annotation.JsonFormat(pattern = "HH:mm") java.time.LocalTime startTime,
        Integer durationMinutes,
        Integer warmUpMinutes,
        Integer trainingMinutes,
        Integer stretchingMinutes,
        Integer cardioMinutes,
        String plannedSessionName,
        List<com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot> plannedTargets,
        boolean saunaSession,
        List<Integer> saunaRoundsMinutes,
        List<Integer> plannedSaunaRoundsMinutes,
        List<String> exercises,
        List<String> warmUps,
        List<String> stretching,
        Integer totalDurationSeconds,
        BigDecimal totalDistanceKm,
        Integer totalCalories,
        BigDecimal strengthVolumeKg
    ) {
    }

    public record WorkoutAssessmentSummary(
        int goalAlignmentScore,
        int estimatedTrainingDemandScore,
        String rationale,
        String strength,
        String improvement,
        String nextWorkoutAction,
        String goalSnapshot
    ) {
    }

    public record WarningContent(
        @NotBlank @Size(max = 2000) String explanation,
        @NotBlank @Size(max = 4000) String evidence,
        @NotBlank @Size(max = 500) String action,
        LocalDate onsetDate,
        @NotNull LocalDate reviewedDate,
        @NotNull @Valid WarningMetricReview metricsReview
    ) {}

    public record CreateWarningRequest(
        @NotNull UUID requestKey,
        @NotNull CoachWarningType type,
        @Valid @NotNull WarningContent content
    ) {}

    public record UpdateWarningRequest(
        @NotNull @PositiveOrZero Long version,
        @Valid @NotNull WarningContent content
    ) {}

    public record ResolveWarningRequest(
        @NotNull @PositiveOrZero Long version,
        @NotNull LocalDate reviewedDate,
        @NotBlank @Size(max = 2000) String rationale,
        @NotNull @Valid WarningMetricReview metricsReview
    ) {}

    public enum WarningView { ACTIVE, HISTORY, REVISIONS }

    public record WarningWriteRequest(
        @PositiveOrZero Long id,
        @Valid CreateWarningRequest create,
        @Valid UpdateWarningRequest update,
        @Valid ResolveWarningRequest resolve
    ) {
        @AssertTrue(message = "Provide exactly one create, update or resolve payload; id is required only for update or resolve")
        public boolean isValidOperation() {
            int operations = (create == null ? 0 : 1) + (update == null ? 0 : 1) + (resolve == null ? 0 : 1);
            return operations == 1 && (create != null ? id == null : id != null);
        }
    }

    public enum ReflectionProposalAction { CREATE, REVIEW, RESOLVE }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ReflectionWarningProposal(ReflectionProposalAction action, NewWarningReview newWarning, ExistingWarningReview existingReview) {}

    public record WarningReadResponse(List<WarningResponse> items, int page, boolean hasMore, boolean hasHistory,
                                      @JsonInclude(JsonInclude.Include.NON_NULL) ReflectionWarningProposal bloodPressureProposal,
                                      @JsonInclude(JsonInclude.Include.NON_NULL) ReflectionWarningProposal weightProposal) {}

    public record WarningResponse(
        Long id, CoachWarningType type,
        CoachWarningStatus status, WarningContent content,
        String resolutionRationale, Instant createdAt, Instant updatedAt,
        Instant resolvedAt, long version, WarningProgress progress
    ) {
        public static WarningResponse from(CoachWarning warning) {
            return from(warning, null);
        }

        public static WarningResponse from(CoachWarning warning, WarningProgress progress) {
            return new WarningResponse(warning.getId(), warning.getType(), warning.getStatus(),
                new WarningContent(warning.getExplanation(), warning.getEvidence(), warning.getAction(), warning.getOnsetDate(), warning.getReviewedDate(), progress == null ? null : progress.metricsReview()),
                warning.getResolutionRationale(), warning.getCreatedAt(), warning.getUpdatedAt(), warning.getResolvedAt(), warning.getVersion(), progress);
        }
    }

    public record WarningPage(List<WarningResponse> items, int page, boolean hasMore) {}
    public record WarningOverview(List<WarningResponse> active, boolean hasHistory) {}

    public record ConfirmedRequest(@AssertTrue boolean confirmed) {
    }

    public enum HealthEntryType {
        WEIGHT,
        BLOOD_PRESSURE,
        MOOD,
        SLEEP,
        BACK_PAIN_EPISODE,
        SICKNESS,
        LIPID_PANEL,
        DISH_RECIPE,
        WORKOUT,
        ROUTINE
    }

    public record CoachRoutineCheckinRequest(@AssertTrue boolean confirmed, @NotNull @jakarta.validation.constraints.Positive Long routineId, @NotNull LocalDate date) {}

    public record CoachRoutineCheckinResponse(Long routineId, LocalDate date, com.jllado.weightcontrol.domain.RoutineCadence cadence, boolean completed, boolean changed) {}

    public record CoachHealthEntryResponse(HealthEntryType type, Object entry) {
    }

    public record RecoveryContext(List<MoodData> moods, List<SleepData> sleeps, int minimumTimeInBedSeconds, int minimumTotalSleepSeconds) {
        public static final int MINIMUM_TIME_IN_BED_SECONDS = 7 * 60 * 60;
        public static final int MINIMUM_TOTAL_SLEEP_SECONDS = 6 * 60 * 60;
    }

    public record BehaviorContext(
        List<CoachDailyStatusData> dailyStatuses,
        List<CoachRoutineEvidence> routines,
        List<PauseSessionData> urgePauses,
        List<CoachRoutineEvidence> weeklyRoutines
    ) {
    }

    public record PauseSessionData(String description, List<PauseIntervalData> intervals) { }

    public record PauseIntervalData(OffsetDateTime startedAt, OffsetDateTime endsAt, OffsetDateTime pausedAt, OffsetDateTime closedAt,
                                   com.jllado.weightcontrol.domain.UrgePause.Status status,
                                   com.jllado.weightcontrol.domain.UrgePause.Answer answer, OffsetDateTime answeredAt,
                                   com.jllado.weightcontrol.domain.DecisionOutcomeType linkedOutcome) { }

    public record CoachDailyStatusData(
        LocalDate date,
        boolean complete,
        BigDecimal routinesPercentage,
        BigDecimal weightPercentage,
        BigDecimal bloodPressurePercentage,
        BigDecimal flexibilityPercentage,
        BigDecimal mindPercentage,
        BigDecimal routinesStatus,
        BigDecimal weightStatus,
        BigDecimal bloodPressureStatus,
        BigDecimal flexibilityStatus,
        BigDecimal mindStatus
    ) {
    }

    public record CoachRoutineData(
        Long id,
        com.jllado.weightcontrol.domain.RoutineCadence cadence,
        String name,
        LocalDate startDate,
        List<String> types,
        List<LocalDate> checkinDates,
        List<LocalDate> completedWeekStarts
    ) {
        public CoachRoutineEvidence evidence() {
            return new CoachRoutineEvidence(cadence, name, startDate, types, checkinDates, completedWeekStarts);
        }
    }

    public record CoachRoutineEvidence(
        com.jllado.weightcontrol.domain.RoutineCadence cadence,
        String name,
        LocalDate startDate,
        List<String> types,
        List<LocalDate> checkinDates,
        List<LocalDate> completedWeekStarts
    ) {
    }

    public record HealthEventsContext(
        List<SicknessData> sicknesses,
        List<BackPainEpisodeData> backPainEpisodes
    ) {
    }

    public record HealthConstraintsContext(List<HealthConstraintData> constraints) {
    }

    public record ActivePlanContext(CoachingPlanData plan) {
    }

    public record HealthConstraintData(
        HealthConstraintType type,
        String title,
        String details,
        HealthConstraintSource source,
        LocalDate startDate,
        LocalDate endDate
    ) {
    }

    public record BackPainEpisodeData(
        LocalDate date,
        LocalTime time,
        MoodPeriod period,
        BackRegion region,
        BackSide side,
        BackPainSeverity severity,
        String note,
        Instant loggedAt,
        boolean backdated,
        List<BackPainWorkoutTiming> workoutTiming
    ) {
    }

    public enum LoggingRelation { BEFORE, DURING, AFTER, UNKNOWN }

    public record BackPainWorkoutTiming(String sessionReference, Instant startTime, Instant endTime, LoggingRelation relation) {}

    public record DecisionsContext(List<DecisionData> outcomes, DecisionRangeSummary summary) {
    }

    public record RecordsContext(
        List<CoachRecordData> current,
        List<CoachRecordEventData> progression,
        int page,
        int pageSize,
        long currentTotal,
        long progressionTotal,
        boolean hasMore
    ) {
    }

    public record CoachRecordData(
        PersonalRecordMetric metric,
        String metricLabel,
        PersonalRecordDomain domain,
        PersonalRecordDirection direction,
        BigDecimal value,
        PersonalRecordUnit unit,
        LocalDate recordDate,
        String subjectType,
        String subjectLabel,
        String qualifierLabel
    ) {
    }

    public record CoachRecordEventData(
        PersonalRecordMetric metric,
        String metricLabel,
        PersonalRecordDomain domain,
        PersonalRecordDirection direction,
        PersonalRecordEventKind kind,
        BigDecimal value,
        BigDecimal previousValue,
        PersonalRecordUnit unit,
        LocalDate recordDate,
        boolean currentRecord,
        String subjectType,
        String subjectLabel,
        String qualifierLabel
    ) {
    }

    public record DecisionData(LocalDate date, DecisionOutcomeType outcome, String reason) {
    }

    public record DecisionRangeSummary(long wins, long misses, BigDecimal winRate, int endingWinStreak) {
    }

    public record CoachNotesContext(List<CoachNoteData> notes) { }
    public record CoachNoteData(LocalDate date, String content) { }

    public record ReflectionsContext(List<RecentReflectionData> reflections) {
    }

    public record ProgressPhotosContext(List<ProgressPhotoSetResponse> photoSets) {
    }
}
