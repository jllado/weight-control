package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.WorkoutDtos.ExerciseRequest;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.CardioMetric;
import com.jllado.weightcontrol.domain.ExerciseMuscleGroup;
import com.jllado.weightcontrol.domain.MuscleGroupRole;
import java.util.Collection;
import java.util.LinkedHashSet;
import com.jllado.weightcontrol.repository.ExerciseRepository;
import com.jllado.weightcontrol.repository.StretchingSetEntryRepository;
import com.jllado.weightcontrol.repository.WorkoutLineRepository;
import jakarta.transaction.Transactional;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
@Transactional
public class ExerciseService {

    private final ExerciseRepository repository;
    private final WorkoutLineRepository workoutLineRepository;
    private final ExerciseImageStorage imageStorage;
    private final StretchingSetEntryRepository stretchingEntries;

    public ExerciseService(ExerciseRepository repository, WorkoutLineRepository workoutLineRepository, ExerciseImageStorage imageStorage, StretchingSetEntryRepository stretchingEntries) {
        this.stretchingEntries = stretchingEntries;
        this.imageStorage = imageStorage;
        this.repository = repository;
        this.workoutLineRepository = workoutLineRepository;
    }

    public List<Exercise> findAll() {
        return repository.findAllByOrderByNameAsc();
    }

    List<Long> availableIdsForPlanRestore(Collection<Long> ids) {
        return repository.findIdsForPlanRestore(ids);
    }

    public Exercise create(ExerciseRequest request) {
        ensureUniqueName(request.name(), null);
        Exercise exercise = new Exercise();
        apply(exercise, request);
        return repository.save(exercise);
    }

    public Exercise update(Long id, ExerciseRequest request) {
        ensureUniqueName(request.name(), id);
        Exercise exercise = repository.findForUpdateById(id).orElseThrow(() -> new NotFoundException("Exercise not found"));
        if (workoutLineRepository.existsByExercise(exercise) && (exercise.getTrackingMode() != request.trackingMode() || exercise.getExerciseType() != request.exerciseType())) {
            throw new BadRequestException("Exercise tracking mode and type cannot change after it has been used");
        }
        if (stretchingEntries.existsByExercise(exercise) && (exercise.getTrackingMode() != request.trackingMode() || exercise.getExerciseType() != request.exerciseType())) {
            throw new BadRequestException("Remove this exercise from saved stretching sets before changing its mode or type");
        }
        apply(exercise, request);
        return repository.save(exercise);
    }

    public void delete(Long id) {
        Exercise exercise = repository.findForUpdateById(id).orElseThrow(() -> new NotFoundException("Exercise not found"));
        if (workoutLineRepository.existsByExercise(exercise)) {
            throw new BadRequestException("Exercise cannot be deleted because it is already used in workouts");
        }
        if (stretchingEntries.existsByExercise(exercise)) {
            throw new BadRequestException("Remove this exercise from saved stretching sets before deleting it");
        }
        imageStorage.deleteAfterCommit(exercise.getCustomImagePath());
        repository.delete(exercise);
    }

    public Exercise require(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Exercise not found"));
    }

    private void apply(Exercise exercise, ExerciseRequest request) {
        if (request.exerciseType() == ExerciseType.STRETCHING && request.trackingMode() != ExerciseTrackingMode.SECONDS) {
            throw new BadRequestException("Stretching exercises require seconds tracking");
        }
        boolean strength = request.exerciseType() == ExerciseType.TRAINING && request.trackingMode() != ExerciseTrackingMode.CARDIO;
        var assignments = request.muscleGroups() == null
            ? request.primaryMuscleGroup() == null ? List.<ExerciseMuscleGroup>of() : List.of(new ExerciseMuscleGroup(request.primaryMuscleGroup(), MuscleGroupRole.PRIMARY))
            : request.muscleGroups().stream().map(item -> new ExerciseMuscleGroup(item.muscleGroup(), item.role())).toList();
        if (strength && assignments.stream().noneMatch(item -> item.getRole() == MuscleGroupRole.PRIMARY)) throw new BadRequestException("At least one primary muscle group is required for strength exercises");
        if (!strength && !assignments.isEmpty()) throw new BadRequestException("Muscle groups apply only to strength exercises");
        if (assignments.stream().map(ExerciseMuscleGroup::getMuscleGroup).distinct().count() != assignments.size()) throw new BadRequestException("A muscle group can only be assigned once");
        exercise.setPrimaryMuscleGroup(assignments.stream().filter(item -> item.getRole() == MuscleGroupRole.PRIMARY).map(ExerciseMuscleGroup::getMuscleGroup).findFirst().orElse(null));
        exercise.setMuscleGroups(new LinkedHashSet<>(assignments));
        exercise.setName(request.name().trim());
        exercise.setDescription(request.description().trim());
        exercise.setTrackingMode(request.trackingMode());
        exercise.setExerciseType(request.exerciseType());
        exercise.setEstimatedSecondsPerSet(request.estimatedSecondsPerSet());
        exercise.setCardioMetric(request.trackingMode() == ExerciseTrackingMode.CARDIO
            ? (request.name().trim().equalsIgnoreCase("Elliptical") ? CardioMetric.CADENCE_RPM : CardioMetric.SPEED_KPH)
            : null);
    }

    private void ensureUniqueName(String name, Long id) {
        boolean exists = id == null
            ? repository.existsByNameIgnoreCase(name.trim())
            : repository.existsByNameIgnoreCaseAndIdNot(name.trim(), id);
        if (exists) {
            throw new BadRequestException("Exercise name already exists");
        }
    }
}
