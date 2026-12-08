package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.PrimaryMuscleGroup;
import com.jllado.weightcontrol.domain.MuscleGroupRole;
import com.jllado.weightcontrol.domain.CardioMetric;
import com.jllado.weightcontrol.domain.StretchingUnit;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.WorkoutAssessmentResponse;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.HistoryEventResponse;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.HistoryEventResponse;

public final class WorkoutDtos {

    private WorkoutDtos() {
    }

    public record WorkoutMilestoneRequest(
        @NotBlank String goal, @NotNull LocalDate goalStartDate, @NotNull LocalDate planStartDate,
        @NotNull LocalDate plannedFinishDate, @NotNull @jakarta.validation.constraints.Positive Integer targetWeeks,
        boolean confirmed
    ) {}

    public record WorkoutPlanProgress(
        long planId, LocalDate planStartDate, LocalDate reviewDate, LocalDate plannedFinishDate,
        LocalDate actualFinishDate, String goal, LocalDate goalStartDate, boolean confirmed, int targetWeeks,
        LocalDate trackingStartDate, LocalDate throughDate, long elapsedDays, Long totalDays,
        int qualifyingWeeks, int currentStreak, int bestStreak, LocalDate achievedDate, List<WorkoutProgressWeek> weeks,
        WorkoutPlanSessionProgress sessionProgress
    ) {}

    public record WorkoutPlanSessionProgress(int logged, int planned, boolean walksOnly) {}

    public record WorkoutProgressWeek(
        LocalDate startDate, LocalDate endDate, LocalDate fromDate, LocalDate throughDate, boolean partial,
        List<LocalDate> workoutDates, List<LocalDate> trainingDates, LocalDate qualifyingDate, boolean qualifies
    ) {}

    public record WorkoutPlanRequest(
        @NotNull LocalDate startDate, @NotNull LocalDate reviewDate, @Size(max = 500) String notes,
        @NotNull @Size(min = 7, max = 7) List<@NotNull @jakarta.validation.Valid WorkoutPlanDayRequest> days
    ) { }
    public record WorkoutPlanSessionRequest(@Size(max = 100) String name, @Size(max = 500) String note,
        @NotNull List<@NotNull @jakarta.validation.Valid WorkoutPlanLineRequest> lines,
        Boolean saunaSession, List<@NotNull @jakarta.validation.constraints.Positive Integer> saunaRoundsMinutes) {
        public WorkoutPlanSessionRequest(String name, String note, List<WorkoutPlanLineRequest> lines) { this(name, note, lines, null, null); }
    }
    public record WorkoutPlanDayRequest(
        @NotNull java.time.DayOfWeek day, @NotNull Boolean rest, @Size(max = 500) String note,
        List<@NotNull @jakarta.validation.Valid WorkoutPlanLineRequest> lines,
        List<@NotNull @jakarta.validation.Valid WorkoutPlanSessionRequest> sessions
    ) {
        public WorkoutPlanDayRequest(java.time.DayOfWeek day, Boolean rest, String note, List<WorkoutPlanLineRequest> lines) {
            this(day, rest, note, lines, null);
        }
    }
    public record WorkoutPlanLineRequest(@NotNull Long exerciseId, @NotEmpty List<@NotNull @jakarta.validation.Valid WorkoutSegmentRequest> segments, StretchingUnit stretchingUnit, @jakarta.validation.constraints.Size(max = 36) String supersetGroupId,
        @jakarta.validation.constraints.PositiveOrZero @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer restSeconds) {
        public WorkoutPlanLineRequest { if (stretchingUnit == null) stretchingUnit = StretchingUnit.SECONDS; }
        public WorkoutPlanLineRequest(Long exerciseId, List<WorkoutSegmentRequest> segments, StretchingUnit stretchingUnit, String supersetGroupId) { this(exerciseId, segments, stretchingUnit, supersetGroupId, null); }
        public WorkoutPlanLineRequest(Long exerciseId, List<WorkoutSegmentRequest> segments, StretchingUnit stretchingUnit) { this(exerciseId, segments, stretchingUnit, null, null); }
    }
    public record WorkoutPlanUpdateRequest(@NotNull @jakarta.validation.Valid WorkoutPlanRequest plan, @NotBlank String updateToken) { }
    public record WorkoutPlanArchiveRequest(@NotBlank String updateToken) { }
    public record WorkoutPlanRestoreRequest(@NotNull LocalDate startDate, @NotNull LocalDate reviewDate, String replaceCurrentToken) { }
    public record CoachWorkoutPlanUpdateRequest(
        @NotNull @jakarta.validation.Valid WorkoutPlanRequest plan, String updateToken,
        @NotNull @jakarta.validation.constraints.AssertTrue Boolean confirmed,
        @NotNull Integer saunaSchemaVersion
    ) { }
    public record WorkoutPlanResponse(Long id, LocalDate startDate, LocalDate reviewDate, String notes,
        List<com.jllado.weightcontrol.domain.WorkoutPlanDay> days, java.time.Instant createdAt,
        java.time.Instant updatedAt, java.time.Instant archivedAt, String updateToken) {
        public static WorkoutPlanResponse from(com.jllado.weightcontrol.domain.WorkoutPlan plan) {
            return new WorkoutPlanResponse(plan.getId(), plan.getStartDate(), plan.getReviewDate(), plan.getNotes(), plan.getDays(), plan.getCreatedAt(), plan.getUpdatedAt(), plan.getArchivedAt(), plan.getUpdateToken());
        }
    }
    public record WorkoutPlanSummary(Long id, LocalDate startDate, LocalDate reviewDate, java.time.Instant archivedAt) {
        public static WorkoutPlanSummary from(com.jllado.weightcontrol.domain.WorkoutPlan plan) { return new WorkoutPlanSummary(plan.getId(), plan.getStartDate(), plan.getReviewDate(), plan.getArchivedAt()); }
    }
    public record WorkoutPlanArchiveResponse(List<WorkoutPlanSummary> items, int page, long totalElements, int totalPages) { }
    public record WorkoutPlanExerciseChoice(Long id, String name, String description, ExerciseTrackingMode trackingMode, ExerciseType exerciseType, CardioMetric cardioMetric) {
        public static WorkoutPlanExerciseChoice from(Exercise exercise) { return new WorkoutPlanExerciseChoice(exercise.getId(), exercise.getName(), exercise.getDescription(), exercise.getTrackingMode(), exercise.getExerciseType(), exercise.getCardioMetric()); }
    }
    public record WorkoutPlanEditContext(WorkoutPlanResponse plan, List<WorkoutPlanExerciseChoice> exercises) { }
    public record WorkoutExerciseSearchResult(String query, List<WorkoutPlanExerciseChoice> exercises) { }

    public record MuscleGroupAssignmentRequest(@NotNull PrimaryMuscleGroup muscleGroup, @NotNull MuscleGroupRole role) { }

    public record ExerciseRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 500) String description,
        @NotNull ExerciseTrackingMode trackingMode,
        @NotNull ExerciseType exerciseType,
        PrimaryMuscleGroup primaryMuscleGroup,
        List<@NotNull @Valid MuscleGroupAssignmentRequest> muscleGroups,
        @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer estimatedSecondsPerSet
    ) {
        private static final java.util.Set<Integer> SET_ESTIMATES = java.util.Set.of(60, 90, 120, 150, 180);

        @com.fasterxml.jackson.annotation.JsonIgnore
        @jakarta.validation.constraints.AssertTrue(message = "Use a 1:00, 1:30, 2:00, 2:30 or 3:00 set estimate. Cardio uses the entered interval duration.")
        public boolean isValidSetEstimate() {
            return estimatedSecondsPerSet == null || (trackingMode != ExerciseTrackingMode.CARDIO && SET_ESTIMATES.contains(estimatedSecondsPerSet));
        }

        public ExerciseRequest(String name, String description, ExerciseTrackingMode trackingMode, ExerciseType exerciseType, PrimaryMuscleGroup primaryMuscleGroup, List<MuscleGroupAssignmentRequest> muscleGroups) {
            this(name, description, trackingMode, exerciseType, primaryMuscleGroup, muscleGroups, null);
        }
        public ExerciseRequest(String name, String description, ExerciseTrackingMode trackingMode, ExerciseType exerciseType, PrimaryMuscleGroup primaryMuscleGroup) {
            this(name, description, trackingMode, exerciseType, primaryMuscleGroup, null);
        }
        public ExerciseRequest(String name, String description, ExerciseTrackingMode trackingMode, ExerciseType exerciseType) {
            this(name, description, trackingMode, exerciseType, null, null);
        }
        public ExerciseRequest(String name, String description, ExerciseTrackingMode trackingMode) {
            this(name, description, trackingMode, ExerciseType.TRAINING, null, null);
        }
    }

    public record TrainingBalanceGroup(PrimaryMuscleGroup muscleGroup, BigDecimal equivalentSets) { }
    public record TrainingBalanceResponse(LocalDate weekStart, LocalDate weekEnd, long totalSets, List<TrainingBalanceGroup> groups) { }

    public record ExerciseResponse(
        Long id,
        String name,
        String description,
        ExerciseTrackingMode trackingMode,
        ExerciseType exerciseType,
        CardioMetric cardioMetric,
        String imageUrl,
        boolean hasCustomImage,
        PrimaryMuscleGroup primaryMuscleGroup,
        List<MuscleGroupAssignmentRequest> muscleGroups,
        Integer estimatedSecondsPerSet
    ) {
        public static ExerciseResponse from(Exercise exercise) {
            return new ExerciseResponse(
                exercise.getId(),
                exercise.getName(),
                exercise.getDescription(),
                exercise.getTrackingMode(),
                exercise.getExerciseType(),
                exercise.getCardioMetric(),
                imageUrl(exercise),
                exercise.getCustomImagePath() != null,
                exercise.getPrimaryMuscleGroup(),
                exercise.getMuscleGroups().stream().map(assignment -> new MuscleGroupAssignmentRequest(assignment.getMuscleGroup(), assignment.getRole())).toList(),
                exercise.getEstimatedSecondsPerSet()
            );
        }
        private static String imageUrl(Exercise exercise) {
            String path = exercise.getCustomImagePath();
            String version = path == null ? exercise.getBuiltInImageKey() : path.substring(path.lastIndexOf('/') + 1);
            return version == null ? null : "/api/workout-exercises/" + exercise.getId() + "/image?v=" + version;
        }
    }

    public record StretchingSetRequest(
        @NotBlank @Size(max = 255) String name,
        @NotEmpty List<@NotNull @Valid StretchingSetEntryRequest> entries
    ) {}

    public record StretchingSetEntryRequest(
        @NotNull Long exerciseId,
        List<@NotNull @DecimalMin("1") Integer> durations,
        StretchingUnit stretchingUnit,
        @JsonDeserialize(contentUsing = DurationMinutesDeserializer.class) List<@NotNull @DecimalMin("1") Integer> breaths
    ) {
        public StretchingSetEntryRequest {
            if (stretchingUnit == null) stretchingUnit = StretchingUnit.SECONDS;
            if (durations == null) durations = List.of();
            if (breaths == null) breaths = List.of();
        }
        @com.fasterxml.jackson.annotation.JsonIgnore
        @jakarta.validation.constraints.AssertTrue(message = "Enter holds only in the selected unit")
        public boolean isValidHolds() { return stretchingUnit == StretchingUnit.SECONDS ? !durations.isEmpty() && breaths.isEmpty() : !breaths.isEmpty() && durations.isEmpty(); }
    }

    public record StretchingSetResponse(Long id, String name, List<StretchingSetEntryRequest> entries) {
        public static StretchingSetResponse from(com.jllado.weightcontrol.domain.StretchingSet set) {
            return new StretchingSetResponse(set.getId(), set.getName(), set.getEntries().stream()
                .map(entry -> new StretchingSetEntryRequest(entry.getExercise().getId(), List.copyOf(entry.getDurations()), entry.getStretchingUnit(), List.copyOf(entry.getBreaths()))).toList());
        }
    }

    public static final class DurationMinutesDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedNumberIntToken()) return (Integer) context.handleUnexpectedToken(Integer.class, parser);
            return parser.getIntValue();
        }
    }

    public record WorkoutRequest(
        @NotNull LocalDate workoutDate,
        @Size(max = 500) String note,
        @NotNull List<@Valid WorkoutLineRequest> lines,
        @JsonFormat(pattern = "HH:mm") LocalTime startTime,
        @DecimalMin("1") @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer durationMinutes,
        @DecimalMin("0") @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer warmUpMinutes,
        @DecimalMin("0") @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer trainingMinutes,
        @DecimalMin("0") @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer stretchingMinutes,
        @DecimalMin("0") @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer cardioMinutes,
        @Size(max = 100) String plannedSessionName,
        List<@Valid PlannedTargetRequest> plannedTargets,
        @jakarta.validation.constraints.Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String recordingKey,
        java.time.Instant endTime,
        boolean saunaSession,
        List<@NotNull @jakarta.validation.constraints.Positive Integer> saunaRoundsMinutes,
        List<@NotNull @jakarta.validation.constraints.Positive Integer> plannedSaunaRoundsMinutes
    ) {
        public WorkoutRequest(LocalDate workoutDate, String note, List<WorkoutLineRequest> lines, LocalTime startTime, Integer durationMinutes, Integer warmUpMinutes, Integer trainingMinutes, Integer stretchingMinutes, Integer cardioMinutes, String plannedSessionName, List<PlannedTargetRequest> plannedTargets, String recordingKey, boolean saunaSession, List<Integer> saunaRoundsMinutes, List<Integer> plannedSaunaRoundsMinutes) {
            this(workoutDate, note, lines, startTime, durationMinutes, warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes, plannedSessionName, plannedTargets, recordingKey, null, saunaSession, saunaRoundsMinutes, plannedSaunaRoundsMinutes);
        }
        public WorkoutRequest(LocalDate workoutDate, String note, List<WorkoutLineRequest> lines, LocalTime startTime, Integer durationMinutes, Integer warmUpMinutes, Integer trainingMinutes, Integer stretchingMinutes, Integer cardioMinutes, String plannedSessionName, List<PlannedTargetRequest> plannedTargets, String recordingKey) {
            this(workoutDate, note, lines, startTime, durationMinutes, warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes, plannedSessionName, plannedTargets, recordingKey, null, false, null, null);
        }
        public WorkoutRequest(LocalDate workoutDate, String note, List<WorkoutLineRequest> lines, LocalTime startTime, Integer durationMinutes, Integer warmUpMinutes, Integer trainingMinutes, Integer stretchingMinutes, Integer cardioMinutes, String plannedSessionName, List<PlannedTargetRequest> plannedTargets) {
            this(workoutDate, note, lines, startTime, durationMinutes, warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes, plannedSessionName, plannedTargets, null, null, false, null, null);
        }
        public WorkoutRequest(LocalDate workoutDate, String note, List<WorkoutLineRequest> lines, LocalTime startTime, Integer durationMinutes, Integer warmUpMinutes, Integer trainingMinutes, Integer stretchingMinutes, Integer cardioMinutes) {
            this(workoutDate, note, lines, startTime, durationMinutes, warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes, null, null, null, null, false, null, null);
        }
    }

    public record PlannedTargetRequest(@NotBlank String exerciseName, String exerciseDescription,
        @NotNull ExerciseTrackingMode trackingMode, @NotNull ExerciseType exerciseType, CardioMetric cardioMetric,
        StretchingUnit stretchingUnit, @NotEmpty List<@Valid WorkoutSegmentRequest> segments, @jakarta.validation.constraints.Size(max = 36) String supersetGroupId) {
        public PlannedTargetRequest(String exerciseName, String exerciseDescription, ExerciseTrackingMode trackingMode, ExerciseType exerciseType, CardioMetric cardioMetric, StretchingUnit stretchingUnit, List<WorkoutSegmentRequest> segments) { this(exerciseName, exerciseDescription, trackingMode, exerciseType, cardioMetric, stretchingUnit, segments, null); }
    }

    public record WorkoutLineRequest(
        @NotNull Long exerciseId,
        @DecimalMin("0") Integer calories,
        @DecimalMin("0") Integer averageHeartRate,
        @NotEmpty List<@Valid WorkoutSegmentRequest> segments,
        StretchingUnit stretchingUnit,
        @jakarta.validation.constraints.Size(max = 36) String supersetGroupId,
        @jakarta.validation.constraints.PositiveOrZero Integer exerciseDurationSeconds
    ) {
        public WorkoutLineRequest { if (stretchingUnit == null) stretchingUnit = StretchingUnit.SECONDS; }
        public WorkoutLineRequest(Long exerciseId, Integer calories, Integer averageHeartRate, List<WorkoutSegmentRequest> segments, StretchingUnit stretchingUnit) { this(exerciseId, calories, averageHeartRate, segments, stretchingUnit, null, null); }
        public WorkoutLineRequest(Long exerciseId, Integer calories, Integer averageHeartRate, List<WorkoutSegmentRequest> segments, StretchingUnit stretchingUnit, String supersetGroupId) { this(exerciseId, calories, averageHeartRate, segments, stretchingUnit, supersetGroupId, null); }
    }

    public record WorkoutSegmentRequest(
        Integer repetitions,
        Integer durationSeconds,
        @DecimalMin("0.0") BigDecimal weight,
        @DecimalMin("0.0") BigDecimal speedKph,
        @DecimalMin("0.0") BigDecimal distanceKm,
        @DecimalMin("0.0") BigDecimal inclinePercent,
        @DecimalMin("0") Integer resistanceLevel,
        @DecimalMin("0") Integer calories,
        @JsonDeserialize(using = DurationMinutesDeserializer.class) Integer breaths,
        @DecimalMin("0.0") BigDecimal cadenceRpm,
        boolean skipped
    ) {
        public WorkoutSegmentRequest(Integer repetitions, Integer durationSeconds, BigDecimal weight, BigDecimal speedKph, BigDecimal distanceKm, BigDecimal inclinePercent, Integer resistanceLevel, Integer calories, Integer breaths) {
            this(repetitions, durationSeconds, weight, speedKph, distanceKm, inclinePercent, resistanceLevel, calories, breaths, null, false);
        }
        public WorkoutSegmentRequest(Integer repetitions, Integer durationSeconds, BigDecimal weight, BigDecimal speedKph, BigDecimal distanceKm, BigDecimal inclinePercent, Integer resistanceLevel, Integer calories, Integer breaths, BigDecimal cadenceRpm) {
            this(repetitions, durationSeconds, weight, speedKph, distanceKm, inclinePercent, resistanceLevel, calories, breaths, cadenceRpm, false);
        }
    }

    public record WorkoutResponse(
        Long id,
        String sessionReference,
        String workoutDateFormat,
        LocalDate workoutDate,
        String note,
        List<WorkoutLineResponse> lines,
        @JsonFormat(pattern = "HH:mm") LocalTime startTime,
        java.time.Instant endTime,
        Integer durationMinutes,
        Integer warmUpMinutes,
        Integer trainingMinutes,
        Integer stretchingMinutes,
        Integer cardioMinutes,
        String plannedSessionName,
        List<WorkoutPlanTargetSnapshot> plannedTargets,
        boolean saunaSession,
        List<Integer> saunaRoundsMinutes,
        List<Integer> plannedSaunaRoundsMinutes
    ) {
        public static WorkoutResponse from(Workout workout) {
            return new WorkoutResponse(
                workout.getId(),
                workout.getSessionReference(),
                DateTimes.formatDate(workout.getWorkoutDate()),
                workout.getWorkoutDate(),
                workout.getNote(),
                workout.getLines().stream().map(WorkoutLineResponse::from).toList(),
                workout.getStartTime(), workout.getEndTime(), workout.getDurationMinutes(), workout.getWarmUpMinutes(), workout.getTrainingMinutes(), workout.getStretchingMinutes(), workout.getCardioMinutes(), workout.getPlannedSessionName(), workout.getPlannedTargets(), workout.isSaunaSession(), workout.getSaunaRoundsMinutes(), workout.getPlannedSaunaRoundsMinutes()
            );
        }
    }

    public record CoachWorkoutEntry(Long id, long updateToken, String recordingKey, boolean assessmentPresent, WorkoutResponse workout) {
        public static CoachWorkoutEntry from(Workout workout, boolean assessmentPresent) {
            return new CoachWorkoutEntry(workout.getId(), workout.getRevision(), workout.getRecordingKey(), assessmentPresent, WorkoutResponse.from(workout));
        }
    }

    public record CoachWorkoutCreateRequest(@NotNull @Valid WorkoutRequest workout, @jakarta.validation.constraints.AssertTrue boolean confirmed) {}

    public record CoachWorkoutUpdateRequest(@NotNull @Valid WorkoutRequest workout,
        @NotNull @jakarta.validation.constraints.PositiveOrZero Long updateToken,
        @jakarta.validation.constraints.AssertTrue boolean confirmed) {}

    public record WorkoutDayResponse(LocalDate workoutDate, String workoutDateFormat, List<WorkoutResponse> sessions, WorkoutAssessmentResponse assessment) {}

    public record DashboardWorkoutResponse(
        List<WorkoutResponse> currentWorkouts,
        List<WorkoutResponse> previousWeekWorkouts,
        List<WorkoutResponse> preloadWorkouts,
        List<HistoryEventResponse> recordEvents,
        List<WorkoutDayResponse> days
    ) {
    }

    public record WorkoutDiaryPageResponse(
        List<WorkoutDayResponse> items,
        List<HistoryEventResponse> recordEvents,
        int page,
        int size,
        long totalElements,
        int totalPages
    ) {
    }

    public record WorkoutLineResponse(
        Long exerciseId,
        String exerciseName,
        String exerciseDescription,
        ExerciseTrackingMode trackingMode,
        ExerciseType exerciseType,
        CardioMetric cardioMetric,
        Integer position,
        Integer calories,
        Integer averageHeartRate,
        List<WorkoutSetResponse> sets,
        List<CardioIntervalResponse> intervals,
        StretchingUnit stretchingUnit,
        String supersetGroupId,
        Integer exerciseDurationSeconds
    ) {
        public static WorkoutLineResponse from(WorkoutLine line) {
            ExerciseTrackingMode mode = line.getExercise().getTrackingMode();
            List<WorkoutSetResponse> sets = mode == ExerciseTrackingMode.CARDIO
                ? List.of()
                : line.getSegments().stream().map(WorkoutSetResponse::from).toList();
            List<CardioIntervalResponse> intervals = mode == ExerciseTrackingMode.CARDIO
                ? line.getSegments().stream().map(CardioIntervalResponse::from).toList()
                : List.of();
            return new WorkoutLineResponse(
                line.getExercise().getId(),
                line.getExercise().getName(),
                line.getExercise().getDescription(),
                mode,
                line.getExercise().getExerciseType(),
                line.getExercise().getCardioMetric(),
                line.getPosition(),
                line.getCalories(),
                line.getAverageHeartRate(),
                sets,
                intervals,
                line.getStretchingUnit(), line.getSupersetGroupId(), line.getExerciseDurationSeconds()
            );
        }
    }

    public record WorkoutSetResponse(
        Integer position,
        Integer repetitions,
        Integer durationSeconds,
        BigDecimal weight,
        Integer breaths,
        boolean skipped
    ) {
        public static WorkoutSetResponse from(WorkoutSegment segment) {
            return new WorkoutSetResponse(
                segment.getPosition(),
                segment.getRepetitions(),
                segment.getDurationSeconds(),
                segment.getWeight(),
                segment.getBreaths(),
                segment.isSkipped()
            );
        }
    }

    public record CardioIntervalResponse(
        Integer position,
        Integer durationSeconds,
        BigDecimal speedKph,
        BigDecimal cadenceRpm,
        BigDecimal distanceKm,
        BigDecimal inclinePercent,
        Integer resistanceLevel,
        boolean skipped
    ) {
        public static CardioIntervalResponse from(WorkoutSegment segment) {
            return new CardioIntervalResponse(
                segment.getPosition(),
                segment.getDurationSeconds(),
                segment.getSpeedKph(),
                segment.getCadenceRpm(),
                segment.getDistanceKm(),
                segment.getInclinePercent(),
                segment.getResistanceLevel(),
                segment.isSkipped()
            );
        }
    }
}
