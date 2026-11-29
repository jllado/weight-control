package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutLineRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutSegmentRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.PlannedTargetRequest;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.domain.WorkoutPlanTargetSnapshot;
import com.jllado.weightcontrol.domain.WorkoutPlanDay;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.WorkoutAssessmentResponse;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutDayResponse;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutResponse;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.CoachWorkoutEntry;
import com.jllado.weightcontrol.domain.WorkoutAssessment;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.repository.WorkoutAssessmentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;

@Service
@Transactional
public class WorkoutService {

    private final WorkoutRepository repository;
    private final ExerciseService exerciseService;
    private final WorkoutAssessmentRepository assessmentRepository;
    private final UserRepository userRepository;
    private final RoutineAutomationService routineAutomationService;
    private final ObjectMapper objectMapper;
    private final WorkoutAssessmentService assessments;

    public WorkoutService(WorkoutRepository repository, ExerciseService exerciseService, WorkoutAssessmentRepository assessmentRepository, UserRepository userRepository, RoutineAutomationService routineAutomationService, ObjectMapper objectMapper, WorkoutAssessmentService assessments) {
        this.repository = repository;
        this.exerciseService = exerciseService;
        this.assessmentRepository = assessmentRepository;
        this.userRepository = userRepository;
        this.routineAutomationService = routineAutomationService;
        this.objectMapper = objectMapper;
        this.assessments = assessments;
    }

    public List<Workout> findAll(User user) {
        List<Workout> workouts = repository.findByUserOrderByWorkoutDateDesc(user);
        initializeLines(workouts);
        return workouts;
    }

    public List<CoachWorkoutEntry> findCoachEntries(User user, LocalDate from, LocalDate to) {
        List<Workout> workouts = repository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, from, to);
        initializeLines(workouts);
        Set<LocalDate> assessedDates = assessmentRepository.findByUserAndWorkoutDateIn(user,
            workouts.stream().map(Workout::getWorkoutDate).distinct().toList()).stream()
            .map(WorkoutAssessment::getWorkoutDate).collect(Collectors.toSet());
        return workouts.stream().map(workout -> CoachWorkoutEntry.from(workout, assessedDates.contains(workout.getWorkoutDate()))).toList();
    }

    public CoachWorkoutEntry coachEntry(User user, Workout workout) {
        boolean assessmentPresent = !assessmentRepository.findByUserAndWorkoutDateIn(user, List.of(workout.getWorkoutDate())).isEmpty();
        initializeLines(List.of(workout));
        return CoachWorkoutEntry.from(workout, assessmentPresent);
    }

    public Page<LocalDate> findDiaryPage(User user, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("Diary page must be non-negative and size must be between 1 and 100");
        }
        return repository.findDiaryDates(user, PageRequest.of(page, size));
    }

    public List<Workout> findOnDates(User user, List<LocalDate> dates) {
        if (dates.isEmpty()) return List.of();
        List<Workout> workouts = repository.findByUserAndWorkoutDateIn(user, dates);
        initializeLines(workouts);
        return workouts;
    }

    public List<WorkoutDayResponse> days(User user, List<Workout> workouts) {
        var assessments = assessmentRepository.findByUserAndWorkoutDateIn(user, workouts.stream().map(Workout::getWorkoutDate).distinct().toList()).stream()
            .collect(Collectors.toMap(WorkoutAssessment::getWorkoutDate, WorkoutAssessmentResponse::from));
        return workouts.stream().collect(Collectors.groupingBy(Workout::getWorkoutDate, LinkedHashMap::new, Collectors.toList()))
            .entrySet().stream().map(entry -> new WorkoutDayResponse(entry.getKey(), DateTimes.formatDate(entry.getKey()),
                entry.getValue().stream().map(WorkoutResponse::from).toList(), assessments.get(entry.getKey()))).toList();
    }

    public List<Workout> findPreloadWorkouts(User user, LocalDate through) {
        return loadSessions(user, repository.findPreloadIds(user, through, PageRequest.of(0, 40)));
    }

    public Optional<Workout> findLatestSauna(User user, LocalDate through) {
        return loadSessions(user, repository.findLatestSaunaIds(user, through, PageRequest.of(0, 1))).stream().findFirst();
    }

    public DashboardWorkouts findDashboardWorkouts(User user, LocalDate date) {
        LocalDate comparableDate = WeeklyMetricsCalculator.comparisonPeriods(user, date).previous().end();
        List<Workout> displayed = repository.findByUserAndWorkoutDateIn(user, List.of(date, comparableDate));
        List<Workout> preloads = findPreloadWorkouts(user, date);
        initializeLines(displayed);
        return new DashboardWorkouts(
            displayed.stream().filter(workout -> workout.getWorkoutDate().equals(date)).toList(),
            displayed.stream().filter(workout -> workout.getWorkoutDate().equals(comparableDate)).toList(),
            preloads
        );
    }

    public Workout create(User user, WorkoutRequest request) {
        return createApp(user, request).workout();
    }

    public CreateResult createApp(User user, WorkoutRequest request) {
        return createWorkout(user, request, request.recordingKey() == null ? null : fingerprint(request), false);
    }

    public CreateResult createCoach(User user, WorkoutRequest request) {
        if (request.recordingKey() == null) throw new BadRequestException("A recording key is required for Coach workout creation");
        return createWorkout(user, request, fingerprint(request), true);
    }

    public record CreateResult(Workout workout, boolean created) {}

    private CreateResult createWorkout(User user, WorkoutRequest request, String fingerprint, boolean coach) {
        userRepository.findByIdForUpdate(user.getId()).orElseThrow();
        if (request.recordingKey() != null) {
            var existing = repository.findByUserAndRecordingKey(user, request.recordingKey());
            if (existing.isPresent()) {
                Workout saved = existing.get();
                if (coach && !fingerprint.equals(saved.getCoachRequestFingerprint()))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This recording key belongs to a different workout");
                if (!coach && !matchesAppRecording(saved, request, fingerprint))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This workout was already saved. Open it in the workout diary to apply your changes.");
                return new CreateResult(saved, false);
            }
        }
        validateRequest(request);
        Workout workout = new Workout();
        workout.setUser(user);
        workout.setRecordingKey(request.recordingKey());
        if (coach) workout.setCoachRequestFingerprint(fingerprint);
        else workout.setAppRequestFingerprint(fingerprint);
        apply(workout, request);
        Workout saved = repository.save(workout);
        routineAutomationService.reconcile(user);
        assessments.refresh(user, request.workoutDate());
        return new CreateResult(saved, true);
    }

    private boolean matchesAppRecording(Workout saved, WorkoutRequest request, String fingerprint) {
        if (saved.getCoachRequestFingerprint() != null) return false;
        if (saved.getAppRequestFingerprint() != null) return fingerprint.equals(saved.getAppRequestFingerprint());

        // Before app fingerprints, only the original, unedited recording can verify a retry.
        // Compare its stored values using the same normalization as creation, without saving.
        if (saved.getRevision() != 0) return false;
        var savedExercises = saved.getLines().stream().map(line -> line.getExercise().getId()).toList();
        if (!savedExercises.equals(request.lines().stream().map(WorkoutLineRequest::exerciseId).toList())) return false;
        try {
            validateRequest(request);
        } catch (BadRequestException invalid) {
            return false;
        }
        var candidate = new Workout();
        candidate.setId(saved.getId());
        candidate.setSessionReference(saved.getSessionReference());
        apply(candidate, request);
        // V88–V90 recordings predate the sauna fields and used NULL for no rounds.
        if (!candidate.isSaunaSession() && saved.getSaunaRoundsMinutes() == null) candidate.setSaunaRoundsMinutes(null);
        return WorkoutResponse.from(saved).equals(WorkoutResponse.from(candidate));
    }

    public Workout update(User user, Long id, WorkoutRequest request) {
        return updateWorkout(user, id, null, request);
    }

    public Workout updateCoach(User user, Long id, long updateToken, WorkoutRequest request) {
        return updateWorkout(user, id, updateToken, request);
    }

    private Workout updateWorkout(User user, Long id, Long updateToken, WorkoutRequest request) {
        userRepository.findByIdForUpdate(user.getId()).orElseThrow();
        validateRequest(request);
        Workout workout = requireOwned(user, id);
        if (updateToken != null && workout.getRevision() != updateToken)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The workout changed. Reload it and review your changes before saving again.");
        if (updateToken != null && !Objects.equals(request.recordingKey(), workout.getRecordingKey()))
            throw new BadRequestException("The recording key cannot change");
        LocalDate previousDate = workout.getWorkoutDate();
        workout.setWorkoutDate(request.workoutDate());
        workout.setNote(blankToNull(request.note()));
        applyPlanSnapshot(workout, request);
        applySauna(workout, request);
        applyTiming(workout, request);
        workout.getLines().clear();
        repository.flush();
        applyLines(workout, request);
        workout.setRevision(workout.getRevision() + 1);
        workout.setUpdatedAt(Instant.now());
        Workout saved = repository.save(workout);
        routineAutomationService.reconcile(user);
        assessments.refresh(user, previousDate, request.workoutDate());
        return saved;
    }

    private String fingerprint(WorkoutRequest request) {
        try {
            byte[] canonical = objectMapper.valueToTree(request).toString().getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public void delete(User user, Long id) {
        userRepository.findByIdForUpdate(user.getId()).orElseThrow();
        Workout workout = requireOwned(user, id);
        repository.delete(workout);
        assessments.refresh(user, workout.getWorkoutDate());
        routineAutomationService.reconcile(user);
    }

    public Workout requireOwned(User user, Long id) {
        Workout workout = repository.findWithLinesById(id).orElseThrow(() -> new NotFoundException("Workout not found"));
        if (!workout.getUser().getId().equals(user.getId())) {
            throw new NotFoundException("Workout not found");
        }
        initializeLines(List.of(workout));
        return workout;
    }

    private List<Workout> loadSessions(User user, List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        List<Workout> workouts = repository.findSessionsByIds(user, ids);
        initializeLines(workouts);
        return workouts;
    }

    private void initializeLines(List<Workout> workouts) {
        for (Workout workout : workouts) {
            for (WorkoutLine line : workout.getLines()) {
                line.getSegments().size();
            }
        }
    }

    private void apply(Workout workout, WorkoutRequest request) {
        workout.setWorkoutDate(request.workoutDate());
        workout.setNote(blankToNull(request.note()));
        applyPlanSnapshot(workout, request);
        applySauna(workout, request);
        applyTiming(workout, request);
        applyLines(workout, request);
    }

    private void applyPlanSnapshot(Workout workout, WorkoutRequest request) {
        workout.setPlannedSessionName(blankToNull(request.plannedSessionName()));
        workout.setPlannedTargets(request.plannedTargets() == null ? null : request.plannedTargets().stream().map(target -> new WorkoutPlanTargetSnapshot(
            target.exerciseName(), target.exerciseDescription(), target.trackingMode(), target.exerciseType(), target.cardioMetric(), target.stretchingUnit(),
            target.segments().stream().map(segment -> new WorkoutPlanDay.Segment(segment.repetitions(), segment.durationSeconds(), scale(segment.weight()), scale(segment.speedKph()), scale(segment.cadenceRpm()), scale(segment.distanceKm()), scale(segment.inclinePercent()), segment.resistanceLevel(), segment.breaths())).toList(), target.supersetGroupId()
        )).toList());
        workout.setPlannedSaunaRoundsMinutes(request.plannedSaunaRoundsMinutes() == null ? null : List.copyOf(request.plannedSaunaRoundsMinutes()));
    }

    private void applySauna(Workout workout, WorkoutRequest request) {
        workout.setSaunaSession(request.saunaSession());
        workout.setSaunaRoundsMinutes(request.saunaSession() ? List.copyOf(request.saunaRoundsMinutes()) : List.of());
    }

    private void applyTiming(Workout workout, WorkoutRequest request) {
        workout.setStartTime(request.startTime());
        workout.setEndTime(request.endTime());
        workout.setWarmUpMinutes(request.warmUpMinutes());
        workout.setTrainingMinutes(request.trainingMinutes());
        workout.setStretchingMinutes(request.stretchingMinutes());
        workout.setCardioMinutes(request.cardioMinutes());
        int sauna = WorkoutSauna.totalMinutes(request.saunaSession(), request.saunaRoundsMinutes());
        Integer duration = request.durationMinutes();
        if (request.warmUpMinutes() != null) duration = Math.toIntExact((long) request.warmUpMinutes() + request.trainingMinutes() + request.stretchingMinutes() + (request.cardioMinutes() == null ? 0 : request.cardioMinutes()) + sauna);
        else if (duration == null && sauna > 0) duration = sauna;
        workout.setDurationMinutes(duration);
    }

    private void applyLines(Workout workout, WorkoutRequest request) {
        for (int i = 0; i < request.lines().size(); i++) {
            WorkoutLineRequest lineRequest = request.lines().get(i);
            Exercise exercise = exerciseService.require(lineRequest.exerciseId());
            WorkoutLine line = new WorkoutLine();
            line.setWorkout(workout);
            line.setExercise(exercise);
            line.setPosition(i);
            line.setSupersetGroupId(lineRequest.supersetGroupId());
            line.setStretchingUnit(lineRequest.stretchingUnit());
            line.setCalories(lineRequest.calories());
            line.setAverageHeartRate(lineRequest.averageHeartRate());
            line.setExerciseDurationSeconds(lineRequest.exerciseDurationSeconds());
            for (int j = 0; j < lineRequest.segments().size(); j++) {
                WorkoutSegmentRequest segmentRequest = lineRequest.segments().get(j);
                WorkoutSegment segment = new WorkoutSegment();
                segment.setWorkoutLine(line);
                segment.setPosition(j);
                segment.setRepetitions(segmentRequest.repetitions());
                segment.setDurationSeconds(segmentRequest.durationSeconds());
                segment.setBreaths(segmentRequest.breaths());
                segment.setWeight(scale(segmentRequest.weight()));
                segment.setSpeedKph(scale(segmentRequest.speedKph()));
                segment.setCadenceRpm(scale(segmentRequest.cadenceRpm()));
                segment.setDistanceKm(scale(segmentRequest.distanceKm()));
                segment.setInclinePercent(scale(segmentRequest.inclinePercent()));
                segment.setResistanceLevel(segmentRequest.resistanceLevel());
                segment.setSkipped(segmentRequest.skipped());
                line.getSegments().add(segment);
            }
            workout.getLines().add(line);
        }
    }

    private void validateRequest(WorkoutRequest request) {
        int sauna = WorkoutSauna.totalMinutes(request.saunaSession(), request.saunaRoundsMinutes());
        if (request.lines().isEmpty() && !request.saunaSession() && request.plannedTargets() == null) throw new BadRequestException("Add at least one exercise or sauna round");
        if (request.plannedSaunaRoundsMinutes() != null) WorkoutSauna.totalMinutes(true, request.plannedSaunaRoundsMinutes());
        if (request.durationMinutes() != null && request.durationMinutes() < sauna) throw new BadRequestException("Session duration cannot be shorter than sauna rounds");
        if (request.warmUpMinutes() != null || request.trainingMinutes() != null || request.stretchingMinutes() != null || request.cardioMinutes() != null) {
            if (request.warmUpMinutes() == null || request.trainingMinutes() == null || request.stretchingMinutes() == null) {
                throw new BadRequestException("Enter all three duration values, using zero for phases you skipped");
            }
            long total = (long) request.warmUpMinutes() + request.trainingMinutes() + request.stretchingMinutes() + (request.cardioMinutes() == null ? 0 : request.cardioMinutes()) + sauna;
            if (total <= 0 || total > Integer.MAX_VALUE) {
                throw new BadRequestException("Total duration must be a positive number of minutes within the supported range");
            }
        }
        if (request.workoutDate().isAfter(LocalDate.now(DateTimes.USER_ZONE))) {
            throw new BadRequestException("Workout date cannot be in the future");
        }
        Set<Long> exerciseIds = new HashSet<>();
        List<String> actualGroups = request.lines().stream().map(WorkoutLineRequest::supersetGroupId).toList();
        if (request.plannedTargets() != null) {
            WorkoutSupersets.validate(request.plannedTargets().stream().map(PlannedTargetRequest::supersetGroupId).toList(), request.plannedTargets().stream().map(target -> target.segments().size()).toList());
            Set<String> plannedGroups = request.plannedTargets().stream().map(PlannedTargetRequest::supersetGroupId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
            WorkoutSupersets.validate(actualGroups, request.lines().stream().map(line -> line.segments().size()).toList(), plannedGroups);
        } else {
            WorkoutSupersets.validate(actualGroups, request.lines().stream().map(line -> line.segments().size()).toList());
        }
        for (WorkoutLineRequest line : request.lines()) {
            if (!exerciseIds.add(line.exerciseId())) {
                throw new BadRequestException("A workout cannot contain the same exercise twice");
            }
            Exercise exercise = exerciseService.require(line.exerciseId());
            validateNonNegative(line.exerciseDurationSeconds(), "Exercise time");
            validateLine(exercise, line, request.plannedTargets() != null);
        }
    }

    private void validateLine(Exercise exercise, WorkoutLineRequest line, boolean allowSkipped) {
        validateNonNegative(line.calories(), "Calories");
        validateNonNegative(line.averageHeartRate(), "Average heart rate");
        switch (exercise.getTrackingMode()) {
            case REPS, SECONDS -> {
                if (line.calories() != null || line.averageHeartRate() != null) {
                    throw new BadRequestException("Only cardio exercises allow top-level calories and average heart rate");
                }
            }
            case CARDIO -> {
            }
        }
        WorkoutTargets.validateWorkout(exercise, line.stretchingUnit(), line.segments(), allowSkipped);
    }

    private void validateNonNegative(Integer value, String name) {
        if (value != null && value < 0) {
            throw new BadRequestException(name + " cannot be negative");
        }
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record DashboardWorkouts(List<Workout> currentWorkouts, List<Workout> previousWeekWorkouts, List<Workout> preloadWorkouts) {
    }
}
