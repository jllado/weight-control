package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jllado.weightcontrol.api.dto.CoachDtos.HealthConstraintData;
import com.jllado.weightcontrol.api.dto.CoachingPlanDtos.CoachingPlanResponse;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutAssessment;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.service.WorkoutWeekAllocation.CreditedSession;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public final class WorkoutAssessmentDtos {

    private WorkoutAssessmentDtos() {
    }

    public record SaveWorkoutAssessmentRequest(
        @Min(1) @Max(10) int goalAlignmentScore,
        @Min(1) @Max(10) int estimatedTrainingDemandScore,
        @NotBlank String rationale,
        @NotBlank String strength,
        @NotBlank String improvement,
        @NotBlank String nextWorkoutAction,
        Instant planUpdatedAt,
        @NotBlank String workoutContextToken,
        @AssertTrue boolean confirmed
    ) {
    }

    public record WorkoutAssessmentResponse(
        int goalAlignmentScore,
        int estimatedTrainingDemandScore,
        String rationale,
        String strength,
        String improvement,
        String nextWorkoutAction,
        String goalSnapshot,
        Instant createdAt,
        Instant updatedAt,
        @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean automatic
    ) {
        public WorkoutAssessmentResponse(int goalAlignmentScore, int estimatedTrainingDemandScore, String rationale,
            String strength, String improvement, String nextWorkoutAction, String goalSnapshot, Instant createdAt, Instant updatedAt) {
            this(goalAlignmentScore, estimatedTrainingDemandScore, rationale, strength, improvement, nextWorkoutAction,
                goalSnapshot, createdAt, updatedAt, false);
        }

        public static WorkoutAssessmentResponse from(WorkoutAssessment assessment) {
            return new WorkoutAssessmentResponse(
                assessment.getGoalAlignmentScore(),
                assessment.getEstimatedTrainingDemandScore(),
                assessment.getRationale(),
                assessment.getStrength(),
                assessment.getImprovement(),
                assessment.getNextWorkoutAction(),
                assessment.getGoalSnapshot(),
                assessment.getCreatedAt(),
                assessment.getUpdatedAt(),
                assessment.isAutomatic()
            );
        }
    }

    public record WorkoutAssessmentContextResponse(
        AssessmentDayData workout,
        AssessmentPlanningWeekData planningWeek,
        AssessmentWeeklyPlanData weeklyPlan,
        CoachingPlanResponse activePlan,
        List<HealthConstraintData> activeConstraints,
        List<AssessmentDayData> recentComparableTraining,
        WorkoutAssessmentResponse currentAssessment,
        Instant planUpdatedAt,
        String workoutContextToken
    ) {
    }

    public record AssessmentPlanningWeekData(LocalDate startDate, LocalDate endDate, List<CreditedSession> creditedSessions) {}

    public record AssessmentWeeklyPlanData(String evidenceStatus, LocalDate startDate, LocalDate reviewDate,
        Instant updatedAt, AssessmentPlannedDayData day) {}

    public record AssessmentPlannedDayData(java.time.DayOfWeek day, boolean rest, String note,
        List<AssessmentPlannedSessionData> sessions) {}

    public record AssessmentPlannedSessionData(String name, String note, String sessionKey,
        List<com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot> plannedTargets,
        boolean saunaSession, List<Integer> saunaRoundsMinutes) {}

    public record AssessmentDayData(LocalDate date, List<AssessmentWorkoutData> sessions) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AssessmentWorkoutData(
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
        List<AssessmentWorkoutLineData> lines
    ) {
        @com.fasterxml.jackson.annotation.JsonProperty
        public String plannedSessionKey() {
            if ((plannedTargets == null || plannedTargets.isEmpty()) && (plannedSaunaRoundsMinutes == null || plannedSaunaRoundsMinutes.isEmpty())) return null;
            return com.jllado.weightcontrol.domain.WorkoutPlanSessionEvidence.key(plannedSessionName,
                plannedTargets == null ? List.of() : plannedTargets,
                plannedSaunaRoundsMinutes == null ? List.of() : plannedSaunaRoundsMinutes);
        }

        public static AssessmentWorkoutData from(Workout workout) {
            return new AssessmentWorkoutData(
                workout.getSessionReference(),
                workout.getWorkoutDate(),
                workout.getNote(),
                workout.getStartTime(), workout.getDurationMinutes(), workout.getWarmUpMinutes(), workout.getTrainingMinutes(), workout.getStretchingMinutes(), workout.getCardioMinutes(), workout.getPlannedSessionName(), workout.getPlannedTargets(), workout.isSaunaSession(), workout.getSaunaRoundsMinutes(), workout.getPlannedSaunaRoundsMinutes(),
                workout.getLines().stream().map(AssessmentWorkoutLineData::from).toList()
            );
        }

        public static AssessmentWorkoutData comparable(Workout workout, Set<Long> exerciseIds) {
            return new AssessmentWorkoutData(
                null,
                workout.getWorkoutDate(),
                null,
                null,
                workout.getDurationMinutes(),
                workout.getWarmUpMinutes(),
                workout.getTrainingMinutes(),
                workout.getStretchingMinutes(),
                workout.getCardioMinutes(),
                null,
                null,
                workout.isSaunaSession(),
                workout.getSaunaRoundsMinutes(),
                null,
                workout.getLines().stream()
                    .filter(line -> exerciseIds.contains(line.getExercise().getId()))
                    .map(AssessmentWorkoutLineData::comparable)
                    .toList()
            );
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AssessmentWorkoutLineData(
        String exercise,
        String description,
        ExerciseTrackingMode trackingMode,
        ExerciseType exerciseType,
        Integer calories,
        Integer averageHeartRate,
        List<AssessmentWorkoutSegmentData> segments,
        com.jllado.weightcontrol.domain.StretchingUnit stretchingUnit,
        String supersetGroupId,
        Integer exerciseDurationSeconds
    ) {
        public static AssessmentWorkoutLineData from(WorkoutLine line) {
            return new AssessmentWorkoutLineData(
                line.getExercise().getName(),
                line.getExercise().getDescription(),
                line.getExercise().getTrackingMode(),
                line.getExercise().getExerciseType(),
                line.getCalories(),
                line.getAverageHeartRate(),
                line.getSegments().stream().map(AssessmentWorkoutSegmentData::from).toList(),
                line.getStretchingUnit(),
                line.getSupersetGroupId(),
                line.getExerciseDurationSeconds()
            );
        }

        public static AssessmentWorkoutLineData comparable(WorkoutLine line) {
            return new AssessmentWorkoutLineData(
                line.getExercise().getName(),
                null,
                line.getExercise().getTrackingMode(),
                line.getExercise().getExerciseType(),
                line.getCalories(),
                line.getAverageHeartRate(),
                line.getSegments().stream().map(AssessmentWorkoutSegmentData::from).toList(),
                line.getStretchingUnit(),
                line.getSupersetGroupId(),
                line.getExerciseDurationSeconds()
            );
        }
    }

    public record AssessmentWorkoutSegmentData(
        Integer repetitions,
        Integer durationSeconds,
        BigDecimal weightKg,
        BigDecimal speedKph,
        BigDecimal cadenceRpm,
        BigDecimal distanceKm,
        BigDecimal inclinePercent,
        Integer resistanceLevel,
        Integer breaths,
        boolean skipped
    ) {
        public static AssessmentWorkoutSegmentData from(WorkoutSegment segment) {
            return new AssessmentWorkoutSegmentData(
                segment.getRepetitions(),
                segment.getDurationSeconds(),
                segment.getWeight(),
                segment.getSpeedKph(),
                segment.getCadenceRpm(),
                segment.getDistanceKm(),
                segment.getInclinePercent(),
                segment.getResistanceLevel(),
                segment.getBreaths(),
                segment.isSkipped()
            );
        }
    }
}
