package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.domain.DashboardReflection;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.repository.DashboardReflectionRepository;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardCoachMetricsServiceTest {

    @Mock
    private DashboardReflectionRepository reflectionRepository;

    @Mock
    private WorkoutRepository workoutRepository;

    @Mock
    private com.jllado.weightcontrol.repository.WorkoutAssessmentRepository assessmentRepository;

    @InjectMocks
    private DashboardCoachMetricsService service;

    private final WeeklyMetricsCalculator weeklyMetricsCalculator = new WeeklyMetricsCalculator();

    @Test
    void returnsWeekScoreAndWorkoutTotalsWithoutWarmUps() {
        service = new DashboardCoachMetricsService(reflectionRepository, workoutRepository, weeklyMetricsCalculator, assessmentRepository);
        User user = new User();
        LocalDate selectedDate = LocalDate.of(2026, 8, 30);
        DashboardReflection rated = reflection(selectedDate, 8);
        DashboardReflection previousRated = reflection(selectedDate.minusWeeks(1), 6);
        DashboardReflection previousPeriodRated = reflection(selectedDate.minusDays(35), 4);
        Workout workout = workout(selectedDate, ExerciseType.TRAINING, "40", 12, 600, "2.5", 120);
        Workout warmUp = workout(selectedDate, ExerciseType.WARM_UP, "200", 100, 3600, "10", 900);
        var assessment = new com.jllado.weightcontrol.domain.WorkoutAssessment();
        assessment.setUser(user); assessment.setWorkoutDate(selectedDate); assessment.setGoalAlignmentScore(8); assessment.setEstimatedTrainingDemandScore(7);
        when(assessmentRepository.findByUserAndWorkoutDateIn(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(assessment));
        Workout previousWorkout = workout(selectedDate.minusWeeks(1), ExerciseType.TRAINING, "30", 10, 300, "1.5", 80);
        Workout laterPreviousWorkout = workout(selectedDate.minusDays(2), ExerciseType.TRAINING, "20", 8, 240, "1", 60);

        when(reflectionRepository.findByUserOrderByReflectionDateDesc(user)).thenReturn(List.of(rated, previousRated, previousPeriodRated));
        when(reflectionRepository.findByUserAndReflectionDateLessThanEqualOrderByReflectionDateDesc(user, selectedDate)).thenReturn(List.of(rated, previousRated, previousPeriodRated));
        when(workoutRepository.findByUserOrderByWorkoutDateDesc(user)).thenReturn(List.of(workout, warmUp, previousWorkout, laterPreviousWorkout));
        when(reflectionRepository.findByUserAndReflectionDateBetweenOrderByReflectionDateAsc(user, selectedDate.minusDays(1), selectedDate.plusDays(5))).thenReturn(List.of(rated));
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, selectedDate.minusDays(1), selectedDate.plusDays(5))).thenReturn(List.of(workout, warmUp));
        when(reflectionRepository.findByUserAndReflectionDateBetweenOrderByReflectionDateAsc(user, selectedDate.minusDays(8), selectedDate.minusDays(2))).thenReturn(List.of(previousRated));
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, selectedDate.minusDays(8), selectedDate.minusDays(2))).thenReturn(List.of(previousWorkout, laterPreviousWorkout));
        when(reflectionRepository.findByUserAndReflectionDateBetweenOrderByReflectionDateAsc(user, selectedDate.minusDays(1), selectedDate)).thenReturn(List.of(rated));
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, selectedDate.minusDays(1), selectedDate)).thenReturn(List.of(workout, warmUp));
        when(reflectionRepository.findByUserAndReflectionDateBetweenOrderByReflectionDateAsc(user, selectedDate.minusDays(8), selectedDate.minusWeeks(1))).thenReturn(List.of(previousRated));
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, selectedDate.minusDays(8), selectedDate.minusWeeks(1))).thenReturn(List.of(previousWorkout));

        var response = service.get(user, selectedDate, DashboardCoachMetricsService.ChartPeriod.ALL);

        assertEquals(3, response.reflections().size());
        assertEquals(8, response.selectedWeek().reflections().getFirst().planProgressScore());
        assertEquals(6, response.previousWeek().reflections().getFirst().planProgressScore());
        assertEquals(8, response.planProgressTrend().latestScore());
        assertEquals(6, response.planProgressTrend().previousScore());
        assertEquals(List.of(selectedDate, selectedDate.minusWeeks(1)), response.planProgressTrend().observations().stream()
            .map(point -> point.date()).toList());
        assertEquals(0, new BigDecimal("7.2").compareTo(response.planProgressTrend().currentThirtyDayAverage()));
        assertEquals(0, new BigDecimal("4.0").compareTo(response.planProgressTrend().previousThirtyDayAverage()));
        assertEquals(2, response.previousWeek().totals().workoutCount());
        assertEquals(selectedDate, response.selectedWeekToDate().endDate());
        assertEquals(selectedDate.minusWeeks(1), response.previousWeekToDate().endDate());
        assertEquals(1, response.previousWeekToDate().totals().workoutCount());
        assertEquals(1, response.selectedWeek().totals().workoutCount());
        assertEquals(1, response.selectedWeek().workouts().size());
        assertEquals(8, response.selectedWeek().workouts().getFirst().goalAlignmentScore());
        assertEquals(7, response.selectedWeek().workouts().getFirst().estimatedTrainingDemandScore());
        assertEquals(3, response.workouts().size());
        assertEquals(600, response.selectedWeek().totals().totalDurationSeconds());
        assertEquals(0, new BigDecimal("2.5").compareTo(response.selectedWeek().totals().totalDistanceKm()));
        assertEquals(120, response.selectedWeek().totals().totalCalories());
        assertEquals(0, new BigDecimal("480").compareTo(response.selectedWeek().totals().strengthVolumeKg()));
    }

    @Test
    void weightsBothPlanScoreWindowsAtTheCalendarBandBoundaries() {
        service = new DashboardCoachMetricsService(reflectionRepository, workoutRepository, weeklyMetricsCalculator, assessmentRepository);
        var user = new User();
        var end = LocalDate.of(2026, 8, 30);
        when(reflectionRepository.findByUserAndReflectionDateLessThanEqualOrderByReflectionDateDesc(user, end)).thenReturn(List.of(
            reflection(end.minusDays(6), 8), reflection(end.minusDays(7), 2),
            reflection(end.minusDays(24), 6), reflection(end.minusDays(25), 2),
            reflection(end.minusDays(36), 2), reflection(end.minusDays(55), 8), reflection(end.minusDays(60), 10)));
        var trend = service.get(user, end, DashboardCoachMetricsService.ChartPeriod.ALL).planProgressTrend();
        assertEquals(8, trend.latestScore());
        assertEquals(2, trend.previousScore());
        assertEquals(new BigDecimal("5.3"), trend.currentThirtyDayAverage());
        assertEquals(new BigDecimal("3.5"), trend.previousThirtyDayAverage());
    }

    @Test
    void omitsPlanProgressTrendWhenNoRatedReflectionExists() {
        service = new DashboardCoachMetricsService(reflectionRepository, workoutRepository, weeklyMetricsCalculator, assessmentRepository);
        User user = new User();
        LocalDate selectedDate = LocalDate.of(2026, 8, 30);
        DashboardReflection unrated = reflection(selectedDate, null);

        when(reflectionRepository.findByUserOrderByReflectionDateDesc(user)).thenReturn(List.of(unrated));
        when(reflectionRepository.findByUserAndReflectionDateLessThanEqualOrderByReflectionDateDesc(user, selectedDate)).thenReturn(List.of(unrated));

        var trend = service.get(user, selectedDate, DashboardCoachMetricsService.ChartPeriod.ALL).planProgressTrend();

        assertNull(trend.latestScore());
        assertNull(trend.previousScore());
        assertNull(trend.currentThirtyDayAverage());
        assertNull(trend.previousThirtyDayAverage());
        assertTrue(trend.observations().isEmpty());
    }

    private DashboardReflection reflection(LocalDate date, Integer score) {
        DashboardReflection reflection = new DashboardReflection();
        reflection.setReflectionDate(date);
        reflection.setTitle("Weekly review");
        reflection.setPlanProgressScore(score);
        reflection.setPlanProgressRationale(score == null ? null : "Completed planned sessions.");
        return reflection;
    }

    private Workout workout(LocalDate date, ExerciseType type, String weight, int repetitions, int duration, String distance, int calories) {
        Exercise exercise = new Exercise();
        exercise.setExerciseType(ExerciseType.TRAINING);
        exercise.setName(type == ExerciseType.WARM_UP ? "Warm-up" : "Squat");
        exercise.setExerciseType(type);
        WorkoutSegment segment = new WorkoutSegment();
        segment.setWeight(new BigDecimal(weight));
        segment.setRepetitions(repetitions);
        segment.setDurationSeconds(duration);
        segment.setDistanceKm(new BigDecimal(distance));
        WorkoutLine line = new WorkoutLine();
        line.setExercise(exercise);
        line.setCalories(calories);
        line.setSegments(List.of(segment));
        Workout workout = new Workout();
        workout.setWorkoutDate(date);
        workout.setLines(List.of(line));
        return workout;
    }
}
