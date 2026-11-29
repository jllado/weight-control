package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutLineRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutSegmentRequest;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.CardioMetric;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutAssessment;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import com.jllado.weightcontrol.util.DateTimes;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class WorkoutServiceTest {

    @Mock
    private WorkoutRepository repository;

    @Mock
    private ExerciseService exerciseService;

    @Mock
    private com.jllado.weightcontrol.repository.UserRepository userRepository;
    @Mock
    private com.jllado.weightcontrol.repository.WorkoutAssessmentRepository assessmentRepository;

    @Mock
    private WorkoutAssessmentService assessments;

    @Mock
    private RoutineAutomationService routineAutomationService;

    @org.junit.jupiter.api.BeforeEach
    void allowUserLock() {
        org.mockito.Mockito.lenient().when(userRepository.findByIdForUpdate(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.of(new User()));
    }

    @org.mockito.Spy
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();

    @InjectMocks
    private WorkoutService service;

    @Test
    void latestSaunaBoundsIdsBeforeLoadingOnlyTheSelectedOwnedSessionWithoutMutationEffects() {
        User owner=new User();owner.setId(1L);LocalDate through=LocalDate.of(2026,11,7);
        Workout source=new Workout();source.setId(9L);
        when(repository.findLatestSaunaIds(owner,through,PageRequest.of(0,1))).thenReturn(List.of(9L));
        when(repository.findSessionsByIds(owner,List.of(9L))).thenReturn(List.of(source));
        assertEquals(Optional.of(source),service.findLatestSauna(owner,through));
        verify(repository).findLatestSaunaIds(owner,through,PageRequest.of(0,1));verify(repository).findSessionsByIds(owner,List.of(9L));
        org.mockito.Mockito.verifyNoMoreInteractions(repository);
        org.mockito.Mockito.verifyNoInteractions(routineAutomationService,assessmentRepository,exerciseService);
    }

    @Test
    void latestSaunaWithoutAnEligibleIdDoesNotLoadSessionGraphs() {
        User owner=new User();LocalDate through=LocalDate.of(2026,11,7);
        when(repository.findLatestSaunaIds(owner,through,PageRequest.of(0,1))).thenReturn(List.of());
        assertEquals(Optional.empty(),service.findLatestSauna(owner,through));
        verify(repository).findLatestSaunaIds(owner,through,PageRequest.of(0,1));org.mockito.Mockito.verifyNoMoreInteractions(repository);
        org.mockito.Mockito.verifyNoInteractions(routineAutomationService,assessmentRepository,exerciseService);
    }

    @Test
    void persistsSupersetMembershipInTheWorkoutResponse() {
        User user = new User();
        Exercise first = new Exercise(); first.setId(3L); first.setName("Press"); first.setTrackingMode(ExerciseTrackingMode.REPS); first.setExerciseType(ExerciseType.TRAINING);
        Exercise second = new Exercise(); second.setId(4L); second.setName("Row"); second.setTrackingMode(ExerciseTrackingMode.REPS); second.setExerciseType(ExerciseType.TRAINING);
        when(exerciseService.require(3L)).thenReturn(first);
        when(exerciseService.require(4L)).thenReturn(second);
        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));
        var segment = new WorkoutSegmentRequest(8, null, BigDecimal.TEN, null, null, null, null, null, null);
        var request = new WorkoutRequest(LocalDate.now(DateTimes.USER_ZONE), null, List.of(
            new WorkoutLineRequest(3L, null, null, List.of(segment, segment), null, "f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1"),
            new WorkoutLineRequest(4L, null, null, List.of(segment, segment), null, "f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1")
        ), null, null, null, null, null, null);

        Workout workout = service.create(user, request);
        var response = com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutResponse.from(workout);

        assertEquals(List.of("f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1", "f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1"), response.lines().stream().map(line -> line.supersetGroupId()).toList());
    }

    @Test
    void editedActualSupersetCanDifferFromImmutablePlannedGroups() {
        User user = new User();
        Exercise first = new Exercise(); first.setId(3L); first.setName("Press"); first.setTrackingMode(ExerciseTrackingMode.REPS); first.setExerciseType(ExerciseType.TRAINING);
        Exercise second = new Exercise(); second.setId(4L); second.setName("Row"); second.setTrackingMode(ExerciseTrackingMode.REPS); second.setExerciseType(ExerciseType.TRAINING);
        when(exerciseService.require(3L)).thenReturn(first);
        when(exerciseService.require(4L)).thenReturn(second);
        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));
        var segment = new WorkoutSegmentRequest(8, null, BigDecimal.TEN, null, null, null, null, null, null);
        String editedGroup = "5d0bb935-bab3-4dc9-a551-4209703e6f84";
        var request = new WorkoutRequest(LocalDate.now(DateTimes.USER_ZONE), null, List.of(
            new WorkoutLineRequest(3L, null, null, List.of(segment), null, editedGroup),
            new WorkoutLineRequest(4L, null, null, List.of(segment), null, editedGroup)
        ), null, null, null, null, null, null, null, List.of(
            new com.jllado.weightcontrol.api.dto.WorkoutDtos.PlannedTargetRequest("Press", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(segment)),
            new com.jllado.weightcontrol.api.dto.WorkoutDtos.PlannedTargetRequest("Row", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(segment))
        ), null);

        Workout workout = service.create(user, request);

        assertEquals(List.of(editedGroup, editedGroup), workout.getLines().stream().map(line -> line.getSupersetGroupId()).toList());
        assertNull(workout.getPlannedTargets().getFirst().supersetGroupId());
        assertNull(workout.getPlannedTargets().get(1).supersetGroupId());
    }

    @Test
    void editedActualSupersetStillRequiresMatchingSetCounts() {
        var segment = new WorkoutSegmentRequest(8, null, BigDecimal.TEN, null, null, null, null, null, null);
        String editedGroup = "5d0bb935-bab3-4dc9-a551-4209703e6f84";
        var request = new WorkoutRequest(LocalDate.now(DateTimes.USER_ZONE), null, List.of(
            new WorkoutLineRequest(3L, null, null, List.of(segment), null, editedGroup),
            new WorkoutLineRequest(4L, null, null, List.of(segment, segment), null, editedGroup)
        ), null, null, null, null, null, null, null, List.of(
            new com.jllado.weightcontrol.api.dto.WorkoutDtos.PlannedTargetRequest("Press", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(segment)),
            new com.jllado.weightcontrol.api.dto.WorkoutDtos.PlannedTargetRequest("Row", null, ExerciseTrackingMode.REPS, ExerciseType.TRAINING, null, null, List.of(segment, segment))
        ), null);

        assertThrows(BadRequestException.class, () -> service.create(new User(), request));
    }

    @Test
    void legacyEditedRecordingReturnsConflictWithoutWriting() {
        User user = new User(); user.setId(7L);
        Workout existing = new Workout(); existing.setRevision(1);
        String recordingKey = "f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1";
        when(repository.findByUserAndRecordingKey(user, recordingKey)).thenReturn(Optional.of(existing));

        var conflict = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.create(user,
            new WorkoutRequest(LocalDate.now(DateTimes.USER_ZONE), null, List.of(), null, null, null, null, null, null, null, null, recordingKey)));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, conflict.getStatusCode());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).save(any(Workout.class));
    }

    @Test
    void savingSaunaReconcilesRoutinesAndRatesOnceAcrossRecordingKeyRetry() {
        User user = new User(); user.setId(7L);
        LocalDate date = LocalDate.of(2026, 8, 20);
        String key = "f04f3d14-c6a7-4e8a-a896-1fd1f1f812f1";
        var request = new WorkoutRequest(date, null, List.of(), null, 15,
            null, null, null, null, null, null, key, true, List.of(15), null);
        when(repository.findByUserAndRecordingKey(user, key)).thenReturn(Optional.empty());
        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));

        var saved = service.create(user, request);
        when(repository.findByUserAndRecordingKey(user, key)).thenReturn(Optional.of(saved));
        org.junit.jupiter.api.Assertions.assertSame(saved, service.create(user, request));

        verify(repository).save(any(Workout.class));
        verify(assessments).refresh(user, date);
        verify(routineAutomationService).reconcile(user);
        org.mockito.Mockito.verifyNoMoreInteractions(assessments, routineAutomationService);
    }

    @Test
    void stretchingOnlyWorkoutRoundTripsTimedSetsAndValidatesDurationAndWeight() {
        User user = new User();
        Exercise exercise = new Exercise();
        exercise.setId(3L);
        exercise.setName("Calf stretch");
        exercise.setExerciseType(ExerciseType.STRETCHING);
        exercise.setTrackingMode(ExerciseTrackingMode.SECONDS);
        when(exerciseService.require(3L)).thenReturn(exercise);
        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));
        var date = LocalDate.now(DateTimes.USER_ZONE);
        var hold = new WorkoutSegmentRequest(null, 30, null, null, null, null, null, null, null);
        Workout workout = service.create(user, new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(3L, null, null, List.of(hold, hold), null)), null, null, null, null, null, null));
        var response = com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutResponse.from(workout);
        assertEquals(ExerciseType.STRETCHING, response.lines().getFirst().exerciseType());
        assertEquals(List.of(30, 30), response.lines().getFirst().sets().stream().map(set -> set.durationSeconds()).toList());
        assertNull(response.lines().getFirst().sets().getFirst().weight());
        for (Integer duration : new Integer[]{null, 0, -5}) {
            var invalid = new WorkoutSegmentRequest(null, duration, null, null, null, null, null, null, null);
            assertThrows(BadRequestException.class, () -> service.create(user, new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(3L, null, null, List.of(invalid), null)), null, null, null, null, null, null)));
        }
        var weighted = new WorkoutSegmentRequest(null, 30, BigDecimal.ONE, null, null, null, null, null, null);
        assertThrows(BadRequestException.class, () -> service.create(user, new WorkoutRequest(date, null, List.of(new WorkoutLineRequest(3L, null, null, List.of(weighted), null)), null, null, null, null, null, null)));
    }

    @Test
    void createAcceptsCardioIntervals() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(3L);
        exercise.setTrackingMode(ExerciseTrackingMode.CARDIO);
        when(exerciseService.require(3L)).thenReturn(exercise);
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            "cardio",
            List.of(new WorkoutLineRequest(3L, 42, 143, List.of(
                new WorkoutSegmentRequest(null, 300, null, BigDecimal.valueOf(8.5), BigDecimal.valueOf(1.25), BigDecimal.ONE, 5, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        Workout workout = assertDoesNotThrow(() -> service.create(user, request));

        assertEquals(143, workout.getLines().getFirst().getAverageHeartRate());
        assertEquals(new BigDecimal("1.25"), workout.getLines().getFirst().getSegments().getFirst().getDistanceKm());
    }

    @Test
    void ellipticalIntervalsPersistCadenceInsteadOfSpeed() {
        User user = new User();
        user.setId(1L);
        Exercise elliptical = new Exercise();
        elliptical.setId(8L);
        elliptical.setName("Elliptical");
        elliptical.setTrackingMode(ExerciseTrackingMode.CARDIO);
        elliptical.setCardioMetric(CardioMetric.CADENCE_RPM);
        when(exerciseService.require(8L)).thenReturn(elliptical);
        when(repository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Workout workout = service.create(user, new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE), null,
            List.of(new WorkoutLineRequest(8L, null, null, List.of(
                new WorkoutSegmentRequest(null, 300, null, null, null, null, null, null, null, new BigDecimal("82"))
            ), null)), null, null, null, null, null, null
        ));

        var interval = com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutResponse.from(workout).lines().getFirst().intervals().getFirst();
        assertEquals(new BigDecimal("82.00"), interval.cadenceRpm());
        assertNull(interval.speedKph());
        assertThrows(BadRequestException.class, () -> service.create(user, new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE), null,
            List.of(new WorkoutLineRequest(8L, null, null, List.of(
                new WorkoutSegmentRequest(null, 300, null, BigDecimal.TEN, null, null, null, null, null, null)
            ), null)), null, null, null, null, null, null
        )));
    }

    @Test
    void dashboardWorkoutsLoadOnlyTheSelectedDatesAndPreloadCandidates() {
        User user = new User();
        LocalDate date = LocalDate.of(2026, 8, 20);
        Workout current = new Workout();
        current.setWorkoutDate(date);
        Workout previous = new Workout();
        previous.setWorkoutDate(date.minusWeeks(1));
        Workout preload = new Workout();
        preload.setWorkoutDate(date.minusDays(2));
        when(repository.findByUserAndWorkoutDateIn(user, List.of(date, date.minusWeeks(1)))).thenReturn(List.of(previous, current));
        when(repository.findPreloadIds(user, date, PageRequest.of(0, 40))).thenReturn(List.of(1L));
        when(repository.findSessionsByIds(user, List.of(1L))).thenReturn(List.of(preload));

        var result = service.findDashboardWorkouts(user, date);

        assertEquals(List.of(current), result.currentWorkouts());
        assertEquals(List.of(previous), result.previousWeekWorkouts());
        assertEquals(List.of(preload), result.preloadWorkouts());
        verify(repository).findByUserAndWorkoutDateIn(user, List.of(date, date.minusWeeks(1)));
        verify(repository).findPreloadIds(user, date, PageRequest.of(0, 40));
    }

    @Test
    void diaryLoadsOnlyTheRequestedPageAndPreloadsAreBounded() {
        User user = new User();
        LocalDate date = LocalDate.of(2026, 8, 20);
        Workout workout = new Workout();
        workout.setWorkoutDate(date);
        workout.setId(1L);
        when(repository.findDiaryDates(user, PageRequest.of(2, 10))).thenReturn(new PageImpl<>(List.of(date), PageRequest.of(2, 10), 31));
        when(repository.findPreloadIds(user, date, PageRequest.of(0, 40))).thenReturn(List.of(1L));
        when(repository.findSessionsByIds(user, List.of(1L))).thenReturn(List.of(workout));

        var page = service.findDiaryPage(user, 2, 10);
        var preloads = service.findPreloadWorkouts(user, date);

        assertEquals(31, page.getTotalElements());
        assertEquals(List.of(workout), preloads);
        verify(repository).findDiaryDates(user, PageRequest.of(2, 10));
        verify(repository).findPreloadIds(user, date, PageRequest.of(0, 40));
    }

    @Test
    void updateRefreshesTheWorkoutWeek() {
        User user = new User();
        user.setId(1L);
        Workout workout = new Workout();
        workout.setId(9L);
        workout.setUser(user);
        workout.setWorkoutDate(LocalDate.now(DateTimes.USER_ZONE));
        Exercise exercise = new Exercise();
        exercise.setId(1L);
        exercise.setTrackingMode(ExerciseTrackingMode.REPS);
        WorkoutRequest request = new WorkoutRequest(
            workout.getWorkoutDate(),
            "Updated workout",
            List.of(new WorkoutLineRequest(1L, null, null, List.of(
                new WorkoutSegmentRequest(8, null, null, null, null, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);
        when(repository.findWithLinesById(9L)).thenReturn(Optional.of(workout));
        when(exerciseService.require(1L)).thenReturn(exercise);
        when(repository.save(workout)).thenReturn(workout);

        service.update(user, 9L, request);

        verify(assessments).refresh(user, workout.getWorkoutDate(), request.workoutDate());
    }

    @Test
    void createPreservesPerformedDurationOutsideFiveSecondSteps() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(2L);
        exercise.setTrackingMode(ExerciseTrackingMode.SECONDS);
        when(exerciseService.require(2L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(2L, null, null, List.of(
                new WorkoutSegmentRequest(null, 17, null, null, null, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));

        Workout workout = service.create(user, request);

        assertEquals(17, workout.getLines().getFirst().getSegments().getFirst().getDurationSeconds());
    }

    @Test
    void createRejectsRepFieldInsideCardio() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(4L);
        exercise.setTrackingMode(ExerciseTrackingMode.CARDIO);
        when(exerciseService.require(4L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(4L, null, null, List.of(
                new WorkoutSegmentRequest(12, 300, null, null, null, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        assertThrows(BadRequestException.class, () -> service.create(user, request));
    }

    @Test
    void createAllowsRepeatedWorkoutDatesWithDistinctSessionReferences() {
        User user = new User();
        Exercise exercise = new Exercise(); exercise.setId(1L); exercise.setTrackingMode(ExerciseTrackingMode.REPS);
        when(exerciseService.require(1L)).thenReturn(exercise);
        when(repository.save(any(Workout.class))).thenAnswer(call -> call.getArgument(0));
        var request = new WorkoutRequest(LocalDate.now(DateTimes.USER_ZONE), null,
            List.of(new WorkoutLineRequest(1L, null, null, List.of(new WorkoutSegmentRequest(10, null, null, null, null, null, null, null, null)), null)), null, null, null, null, null, null);
        var first = service.create(user, request);
        var second = service.create(user, request);
        assertEquals(first.getWorkoutDate(), second.getWorkoutDate());
        org.junit.jupiter.api.Assertions.assertNotEquals(first.getSessionReference(), second.getSessionReference());
    }

    @Test
    void createRejectsAverageHeartRateInsideNonCardio() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(5L);
        exercise.setTrackingMode(ExerciseTrackingMode.REPS);
        when(exerciseService.require(5L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(5L, null, 140, List.of(
                new WorkoutSegmentRequest(10, null, null, null, null, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        assertThrows(BadRequestException.class, () -> service.create(user, request));
    }

    @Test
    void createRejectsDistanceInsideNonCardio() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(6L);
        exercise.setTrackingMode(ExerciseTrackingMode.SECONDS);
        when(exerciseService.require(6L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(6L, null, null, List.of(
                new WorkoutSegmentRequest(null, 300, null, null, BigDecimal.ONE, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        assertThrows(BadRequestException.class, () -> service.create(user, request));
    }

    @Test
    void createRejectsNegativeAverageHeartRate() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(7L);
        exercise.setTrackingMode(ExerciseTrackingMode.CARDIO);
        when(exerciseService.require(7L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(7L, null, -1, List.of(
                new WorkoutSegmentRequest(null, 300, null, null, null, null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        assertThrows(BadRequestException.class, () -> service.create(user, request));
    }

    @Test
    void createRejectsNegativeDistance() {
        User user = new User();
        user.setId(1L);
        Exercise exercise = new Exercise();
        exercise.setId(8L);
        exercise.setTrackingMode(ExerciseTrackingMode.CARDIO);
        when(exerciseService.require(8L)).thenReturn(exercise);

        WorkoutRequest request = new WorkoutRequest(
            LocalDate.now(DateTimes.USER_ZONE),
            null,
            List.of(new WorkoutLineRequest(8L, null, null, List.of(
                new WorkoutSegmentRequest(null, 300, null, null, BigDecimal.valueOf(-1), null, null, null, null)
            ), null)),
            null, null, null, null, null
        , null);

        assertThrows(BadRequestException.class, () -> service.create(user, request));
    }
}
