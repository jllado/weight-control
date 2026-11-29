package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.PersonalRecordSnapshotRepository;
import com.jllado.weightcontrol.repository.PersonalRecordEventRepository;
import com.jllado.weightcontrol.repository.PersonalRecordSettingRepository;
import com.jllado.weightcontrol.repository.DailyStatusRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PersonalRecordServiceTest {

    @Mock
    private PersonalRecordSnapshotRepository repository;
    @Mock
    private PersonalRecordEventRepository eventRepository;
    @Mock
    private PersonalRecordSettingRepository settingRepository;
    @Mock
    private WeightService weightService;
    @Mock
    private WorkoutService workoutService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoutineService routineService;

    @Mock
    private BloodPressureService bloodPressureService;
    @Mock
    private LipidPanelService lipidPanelService;

    @Mock private MealService mealService;
    @Mock private WeeklyCaloriePlanService caloriePlans;

    private PersonalRecordService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new PersonalRecordService(repository, eventRepository, settingRepository, new PersonalRecordCalculator(), weightService, workoutService,
            bloodPressureService, lipidPanelService, mock(MoodService.class), mock(SleepService.class), mealService, caloriePlans,
            mock(FastingPeriodService.class), routineService, mock(DailyStatusRepository.class), userRepository);
        user = new User();
        user.setId(1L);
        lenient().when(settingRepository.findByUser(user)).thenReturn(List.of());
        lenient().when(userRepository.findByIdForUpdate(1L)).thenReturn(java.util.Optional.of(user));
    }

    @Test
    void currentReadsAndFiltersTheOwnedSnapshot() {
        Exercise squat = new Exercise();
        squat.setExerciseType(ExerciseType.TRAINING);
        squat.setId(10L);
        squat.setName("Squat");
        PersonalRecordSnapshot body = snapshot(PersonalRecordMetric.BODY_WEIGHT, null, null, "79");
        PersonalRecordSnapshot workout = snapshot(PersonalRecordMetric.WORKOUT_REPETITIONS, squat, "40", "12");
        when(repository.findByUser(user)).thenReturn(List.of(workout, body));

        var records = service.current(user, PersonalRecordDomain.WORKOUT, null, 10L);

        assertEquals(1, records.size());
        assertEquals("Squat", records.getFirst().subject().label());
        assertEquals(new BigDecimal("40"), records.getFirst().qualifier().loadKg());
        verify(repository).findByUser(user);
    }

    @Test
    void historyIsSourceDerivedFilteredAndPaginated() {
        when(eventRepository.findByUser(user)).thenReturn(List.of(
            event("first", PersonalRecordMetric.BODY_WEIGHT, PersonalRecordEventKind.FIRST, "2026-08-01", 1L),
            event("improved", PersonalRecordMetric.BODY_WEIGHT, PersonalRecordEventKind.IMPROVED, "2026-08-08", 2L),
            event("tied", PersonalRecordMetric.BODY_WEIGHT, PersonalRecordEventKind.TIED, "2026-08-15", 3L)
        ));

        var page = service.history(user, PersonalRecordDomain.BODY, PersonalRecordMetric.BODY_WEIGHT, null, Set.of(), null, 0, 2);

        assertEquals(3, page.totalElements());
        assertEquals(2, page.items().size());
        assertEquals(PersonalRecordEventKind.TIED, page.items().getFirst().kind());
        var exact = service.history(user, null, null, null, Set.of(), page.items().getFirst().eventKey(), 0, 25);
        assertEquals(1, exact.totalElements());
        assertEquals(page.items().getFirst().eventKey(), exact.items().getFirst().eventKey());
    }

    @Test
    void workoutHistoryReadsOnlyTheRequestedPersistedEvents() {
        Exercise exercise = new Exercise();
        exercise.setExerciseType(ExerciseType.TRAINING);
        exercise.setId(3L);
        exercise.setName("Squat");
        exercise.setTrackingMode(ExerciseTrackingMode.REPS);
        PersonalRecordEvent persisted = event("workout", PersonalRecordMetric.WORKOUT_REPETITIONS, PersonalRecordEventKind.IMPROVED, "2026-08-08", 11L);
        persisted.setExercise(exercise);
        when(eventRepository.findByUserAndSourceTypeAndSourceIdIn(user, PersonalRecordSourceType.WORKOUT, Set.of(11L))).thenReturn(List.of(persisted));

        var events = service.workoutHistory(user, Set.of(11L));

        var repetitionEvent = events.stream().filter(event -> event.metric() == PersonalRecordMetric.WORKOUT_REPETITIONS).findFirst().orElseThrow();
        assertEquals(PersonalRecordEventKind.IMPROVED, repetitionEvent.kind());
        assertEquals(11L, repetitionEvent.source().id());
        verifyNoInteractions(workoutService, weightService, routineService);
    }

    @Test
    void routineAchievementsOccurOnlyWhenANewBestReachesAMilestone() {
        Routine routine = new Routine();
        routine.setId(7L);
        routine.setName("Walk");
        routine.setBestStrike(21);
        routine.setPersonalRecordsEnabled(true);
        RoutineCheckin checkin = new RoutineCheckin();
        checkin.setId(8L);
        checkin.setRoutine(routine);
        checkin.setCheckedAt(OffsetDateTime.parse("2026-08-20T08:00:00+02:00"));

        var milestone = service.routineMilestoneAchievement(user, new RoutineService.RoutineCheckinResult(routine, checkin, 20));
        routine.setBestStrike(22);
        var ordinaryDay = service.routineMilestoneAchievement(user, new RoutineService.RoutineCheckinResult(routine, checkin, 21));

        assertEquals(1, milestone.size());
        assertEquals(new BigDecimal("21"), milestone.getFirst().value());
        assertEquals(0, ordinaryDay.size());

        routine.setPersonalRecordsEnabled(false);
        assertEquals(0, service.routineMilestoneAchievement(user, new RoutineService.RoutineCheckinResult(routine, checkin, 20)).size());
    }

    @Test
    void coachContextReturnsAllCurrentRecordsAndOnlyRangedProgressionWithoutSourceIdentifiers() {
        when(weightService.findAll(user)).thenReturn(List.of(
            weight(1L, "2026-08-01T08:00:00+02:00", "80"),
            weight(2L, "2026-08-08T08:00:00+02:00", "79"),
            weight(3L, "2026-08-15T08:00:00+02:00", "78")
        ));
        when(workoutService.findAll(user)).thenReturn(List.of());
        when(eventRepository.findByUser(user)).thenReturn(List.of(
            event("progression-1", PersonalRecordMetric.BODY_WEIGHT, PersonalRecordEventKind.IMPROVED, "2026-08-08", 2L),
            event("progression-2", PersonalRecordMetric.BODY_WEIGHT, PersonalRecordEventKind.IMPROVED, "2026-08-09", 3L)
        ));

        var context = service.coachContext(
            user,
            java.time.LocalDate.parse("2026-08-08"),
            java.time.LocalDate.parse("2026-08-10"),
            0,
            10
        );

        assertEquals(5, context.current().size());
        assertEquals(2, context.progression().size());
        assertEquals(5, context.currentTotal());
        assertEquals(2, context.progressionTotal());
        assertFalse(context.hasMore());
        assertEquals(java.time.LocalDate.parse("2026-08-09"), context.progression().getFirst().recordDate());
        assertEquals("Body", context.progression().getFirst().subjectLabel());

        var lastPage = service.coachContext(
            user,
            java.time.LocalDate.parse("2026-08-08"),
            java.time.LocalDate.parse("2026-08-10"),
            1,
            10
        );

        assertEquals(0, lastPage.current().size());
        assertEquals(0, lastPage.progression().size());
        assertFalse(lastPage.hasMore());
    }

    private PersonalRecordEvent event(String key, PersonalRecordMetric metric, PersonalRecordEventKind kind, String date, Long sourceId) {
        PersonalRecordEvent event = new PersonalRecordEvent();
        event.setEventKey(key);
        event.setMetric(metric);
        event.setDomain(metric.getDomain());
        event.setDirection(metric.getDirection());
        event.setKind(kind);
        event.setValue(new BigDecimal("79"));
        event.setRecordDate(LocalDate.parse(date));
        event.setSourceType(metric.getDomain() == PersonalRecordDomain.WORKOUT ? PersonalRecordSourceType.WORKOUT : PersonalRecordSourceType.WEIGHT);
        event.setSourceId(sourceId);
        return event;
    }

    @Test
    void completedPlanEditUsesRecordedTargetsForWeeksAndFullPeriodProfileTargetsForMonthsAndRollingRecords() {
        LocalDate saturday = LocalDate.parse("2026-08-01");
        LocalDate monday = saturday.plusDays(2);
        user.setLastCompletedDashboardDate(LocalDate.parse("2026-08-31"));
        user.getPlanningWeekChanges().add(new PlanningWeekChange(user, monday));
        user.setTypicalCaloriesSaturday(2000);
        user.setTypicalCaloriesSunday(3400);
        user.setTypicalCaloriesMonday(2000);
        user.setTypicalCaloriesTuesday(2000);
        user.setTypicalCaloriesWednesday(2000);
        user.setTypicalCaloriesThursday(2000);
        user.setTypicalCaloriesFriday(2000);
        var setting = new PersonalRecordSetting();
        setting.setMetric(PersonalRecordCatalogMetric.TARGET_DIFFERENCE_KCAL);
        setting.setMode(PersonalRecordMode.BOTH);
        when(settingRepository.findByUser(user)).thenReturn(List.of(setting));
        when(mealService.findAll(user)).thenReturn(List.of(
            meal(1L, saturday, 0), meal(2L, monday, 500), meal(3L, monday, 1600),
            meal(4L, monday.plusDays(1), 2300), meal(5L, monday.plusMonths(1), 9000)
        ));
        when(caloriePlans.effectiveTargets(user, saturday, monday.plusDays(1))).thenReturn(List.of(
            new WeeklyCaloriePlanService.EffectiveCalorieTarget(saturday, 1800, 0),
            new WeeklyCaloriePlanService.EffectiveCalorieTarget(saturday.plusDays(1), 4000, 0),
            new WeeklyCaloriePlanService.EffectiveCalorieTarget(monday, 2000, 0),
            new WeeklyCaloriePlanService.EffectiveCalorieTarget(monday.plusDays(1), 2200, 0)
        ));

        service.refreshCalorieTargetRecords(new WeeklyCaloriePlanService.CaloriePlanSaved(user, saturday));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PersonalRecordSnapshot>> snapshots = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(snapshots.capture());
        var differences = snapshots.getValue().stream()
            .filter(record -> record.getMetric().getCatalogMetric() == PersonalRecordCatalogMetric.TARGET_DIFFERENCE_KCAL).toList();
        assertTrue(differences.stream().anyMatch(record -> record.getSubjectType().equals("WEEKLY")
            && record.getRecordDate().equals(saturday.plusDays(1)) && record.getValue().intValueExact() == -1800));
        assertTrue(differences.stream().anyMatch(record -> record.getSubjectType().equals("WEEKLY")
            && record.getRecordDate().equals(monday.plusDays(6)) && record.getValue().intValueExact() == 100));
        // Three recorded dates average 1,466.67 kcal. August has five Sundays and the 30 days ending August 4 have four.
        assertTrue(differences.stream().anyMatch(record -> record.getSubjectType().equals("MONTHLY")
            && record.getRecordDate().equals(user.getLastCompletedDashboardDate()) && record.getValue().compareTo(new BigDecimal("-759.14")) == 0));
        assertTrue(differences.stream().anyMatch(record -> record.getSubjectType().equals("ROLLING_30")
            && record.getRecordDate().equals(monday.plusDays(1)) && record.getValue().compareTo(new BigDecimal("-720.00")) == 0));
        verify(caloriePlans).effectiveTargets(user, saturday, monday.plusDays(1));
    }

    private Meal meal(Long id, LocalDate date, int calories) {
        var meal = new Meal();
        meal.setId(id);
        meal.setMealType(MealType.DINNER);
        meal.setMealSequence(id.intValue());
        meal.setMealDate(date);
        meal.setCalories(calories);
        return meal;
    }

    @Test
    void rebuildReturnsOnlyStrictCreateAchievements() {
        Weight weight = weight(2L, "2026-08-08T08:00:00+02:00", "79");
        when(weightService.findAll(user)).thenReturn(List.of(weight));
        when(workoutService.findAll(user)).thenReturn(List.of());
        Map<String, BigDecimal> previous = Map.of(
            "BODY_WEIGHT", new BigDecimal("80"),
            "BODY_FAT_MASS", new BigDecimal("17"),
            "BODY_FAT_PERCENTAGE", new BigDecimal("21"),
            "BODY_MUSCLE_MASS", new BigDecimal("63"),
            "BODY_MUSCLE_PERCENTAGE", new BigDecimal("79")
        );

        var achievements = service.rebuildAndFindAchievements(user, previous, PersonalRecordSourceType.WEIGHT, 2L, true);

        assertEquals(5, achievements.size());
        assertEquals(PersonalRecordEventKind.IMPROVED, achievements.getFirst().kind());
        verify(repository, never()).deleteByUser(user);
        verify(repository).saveAll(anyList());
        verify(eventRepository, never()).deleteByUser(user);
        verify(eventRepository).saveAll(argThat(events -> {
            var iterator = events.iterator();
            return iterator.hasNext() && iterator.next().getEventKey() != null;
        }));
        verify(userRepository).findByIdForUpdate(1L);

        assertEquals(List.of(), service.rebuildAndFindAchievements(user, previous, PersonalRecordSourceType.WEIGHT, 2L, false));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rebuildLeavesUnchangedSnapshotsAndEventsUntouched() {
        Weight weight = weight(2L, "2026-08-08T08:00:00+02:00", "79");
        when(weightService.findAll(user)).thenReturn(List.of(weight));
        when(workoutService.findAll(user)).thenReturn(List.of());

        service.rebuild(user);

        ArgumentCaptor<Iterable<PersonalRecordSnapshot>> snapshots = ArgumentCaptor.forClass(Iterable.class);
        ArgumentCaptor<Iterable<PersonalRecordEvent>> events = ArgumentCaptor.forClass(Iterable.class);
        verify(repository).saveAll(snapshots.capture());
        verify(eventRepository).saveAll(events.capture());
        when(repository.findByUser(user)).thenReturn(toList(snapshots.getValue()));
        when(eventRepository.findByUser(user)).thenReturn(toList(events.getValue()));
        clearInvocations(repository, eventRepository);

        service.rebuild(user);

        verify(repository).findByUser(user);
        verify(eventRepository).findByUser(user);
        verify(repository, never()).saveAll(anyList());
        verify(eventRepository, never()).saveAll(anyList());
        verify(repository, never()).deleteAll(any());
        verify(eventRepository, never()).deleteAll(any());
    }

    @Test
    void catalogUsesDefaultsAndOwnedOverrides() {
        PersonalRecordSetting setting = new PersonalRecordSetting();
        setting.setMetric(PersonalRecordCatalogMetric.BODY_WEIGHT);
        setting.setMode(PersonalRecordMode.BOTH);
        when(settingRepository.findByUser(user)).thenReturn(List.of(setting));

        var catalog = service.catalog(user);

        assertEquals(PersonalRecordCatalogMetric.values().length - 1, catalog.size());
        assertFalse(catalog.stream().anyMatch(metric -> metric.key() == PersonalRecordCatalogMetric.ROUTINE_BEST_STREAK));
        assertEquals(PersonalRecordMode.BOTH, catalog.stream().filter(metric -> metric.key() == PersonalRecordCatalogMetric.BODY_WEIGHT).findFirst().orElseThrow().mode());
        assertEquals(PersonalRecordMode.DISABLED, catalog.stream().filter(metric -> metric.key() == PersonalRecordCatalogMetric.MOOD).findFirst().orElseThrow().defaultMode());
        assertEquals(PersonalRecordMode.MAXIMUM, catalog.stream().filter(metric -> metric.key() == PersonalRecordCatalogMetric.WORKOUT_HEAVIEST_LOAD).findFirst().orElseThrow().defaultMode());
        assertEquals(PersonalRecordMode.MAXIMUM, catalog.stream().filter(metric -> metric.key() == PersonalRecordCatalogMetric.FASTING_DURATION)
            .findFirst().orElseThrow().mode());
        assertTrue(catalog.stream().filter(metric -> metric.domain() == PersonalRecordDomain.NUTRITION && metric.key() != PersonalRecordCatalogMetric.FASTING_DURATION)
            .allMatch(metric -> metric.defaultMode() == PersonalRecordMode.DISABLED && metric.mode() == PersonalRecordMode.DISABLED));
    }

    @Test
    void vitalDefaultsPreserveStoredOverrides() {
        PersonalRecordSetting setting = new PersonalRecordSetting();
        setting.setMetric(PersonalRecordCatalogMetric.BLOOD_PRESSURE_SYSTOLIC);
        setting.setMode(PersonalRecordMode.DISABLED);
        when(settingRepository.findByUser(user)).thenReturn(List.of(setting));
        Map<PersonalRecordCatalogMetric, PersonalRecordMode> defaults = Map.of(
            PersonalRecordCatalogMetric.BLOOD_PRESSURE_SYSTOLIC, PersonalRecordMode.BOTH,
            PersonalRecordCatalogMetric.BLOOD_PRESSURE_DIASTOLIC, PersonalRecordMode.BOTH,
            PersonalRecordCatalogMetric.LIPID_TOTAL_CHOLESTEROL, PersonalRecordMode.MINIMUM,
            PersonalRecordCatalogMetric.LIPID_HDL, PersonalRecordMode.MAXIMUM,
            PersonalRecordCatalogMetric.LIPID_LDL, PersonalRecordMode.MINIMUM,
            PersonalRecordCatalogMetric.LIPID_TRIGLYCERIDES, PersonalRecordMode.MINIMUM
        );

        var catalog = service.catalog(user);

        defaults.forEach((key, mode) -> {
            var metric = catalog.stream().filter(entry -> entry.key() == key).findFirst().orElseThrow();
            assertEquals(mode, metric.defaultMode());
            assertEquals(key == setting.getMetric() ? PersonalRecordMode.DISABLED : mode, metric.mode());
        });
    }

    @Test
    void startupRebuildPopulatesHistoricalVitalRecordsWithDefaults() {
        BloodPressure first = new BloodPressure();
        first.setId(10L); first.setMeasuredAt(OffsetDateTime.parse("2026-08-01T08:00:00+02:00")); first.setUpper(120); first.setLower(75);
        BloodPressure second = new BloodPressure();
        second.setId(11L); second.setMeasuredAt(OffsetDateTime.parse("2026-08-02T08:00:00+02:00")); second.setUpper(110); second.setLower(70);
        LipidPanel firstPanel = new LipidPanel();
        firstPanel.setId(12L); firstPanel.setPanelDate(LocalDate.parse("2026-08-01")); firstPanel.setTotalCholesterol(200); firstPanel.setHdlCholesterol(50); firstPanel.setLdlCholesterol(120); firstPanel.setTriglycerides(100);
        LipidPanel secondPanel = new LipidPanel();
        secondPanel.setId(13L); secondPanel.setPanelDate(LocalDate.parse("2026-08-02")); secondPanel.setTotalCholesterol(180); secondPanel.setHdlCholesterol(60); secondPanel.setLdlCholesterol(100); secondPanel.setTriglycerides(90);
        when(bloodPressureService.findAll(user)).thenReturn(List.of(first, second));
        when(lipidPanelService.findAll(user)).thenReturn(List.of(firstPanel, secondPanel));
        when(userRepository.findByAccessRoleAndAccessRevokedFalse(AccessRole.OWNER)).thenReturn(List.of(user));

        new PersonalRecordStartupRebuild(userRepository, service).run(null);

        ArgumentCaptor<List<PersonalRecordSnapshot>> saved = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        var records = saved.getValue();
        Map<PersonalRecordMetric, Integer> expected = Map.of(
            PersonalRecordMetric.BLOOD_PRESSURE_SYSTOLIC_MINIMUM, 110,
            PersonalRecordMetric.BLOOD_PRESSURE_SYSTOLIC_MAXIMUM, 120,
            PersonalRecordMetric.BLOOD_PRESSURE_DIASTOLIC_MINIMUM, 70,
            PersonalRecordMetric.BLOOD_PRESSURE_DIASTOLIC_MAXIMUM, 75,
            PersonalRecordMetric.LIPID_TOTAL_CHOLESTEROL_MINIMUM, 180,
            PersonalRecordMetric.LIPID_HDL_MAXIMUM, 60,
            PersonalRecordMetric.LIPID_LDL_MINIMUM, 100,
            PersonalRecordMetric.LIPID_TRIGLYCERIDES_MINIMUM, 90
        );
        assertEquals(expected.size(), records.size());
        expected.forEach((metric, value) -> {
            var record = records.stream().filter(entry -> entry.getMetric() == metric).findFirst().orElseThrow();
            assertEquals(BigDecimal.valueOf(value), record.getValue());
            boolean pressureMaximum = metric.getCatalogMetric().name().startsWith("BLOOD_PRESSURE") && metric.getDirection() == PersonalRecordDirection.MAXIMUM;
            assertEquals(LocalDate.parse(pressureMaximum ? "2026-08-01" : "2026-08-02"), record.getRecordDate());
        });
    }

    @Test
    void replacingSettingsStoresOnlyOverridesAndRebuildsWithoutAchievements() {
        service.replaceSettings(user, new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingsRequest(List.of(
            new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingOverrideRequest(PersonalRecordCatalogMetric.BODY_WEIGHT, PersonalRecordMode.BOTH),
            new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingOverrideRequest(PersonalRecordCatalogMetric.MOOD, PersonalRecordMode.MAXIMUM)
        )));

        verify(settingRepository).deleteByUser(user);
        verify(settingRepository).saveAll(argThat(settings -> {
            var iterator = settings.iterator();
            return iterator.hasNext() && iterator.next().getMetric() == PersonalRecordCatalogMetric.BODY_WEIGHT
                && iterator.hasNext() && iterator.next().getMetric() == PersonalRecordCatalogMetric.MOOD
                && !iterator.hasNext();
        }));
        verify(repository, never()).deleteByUser(user);
    }

    @Test
    void replacingSettingsRejectsDuplicateMetricsBeforeChangingOwnedSettings() {
        var request = new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingsRequest(List.of(
            new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingOverrideRequest(PersonalRecordCatalogMetric.BODY_WEIGHT, PersonalRecordMode.MINIMUM),
            new com.jllado.weightcontrol.api.dto.PersonalRecordDtos.SettingOverrideRequest(PersonalRecordCatalogMetric.BODY_WEIGHT, PersonalRecordMode.MAXIMUM)
        ));

        assertThrows(BadRequestException.class, () -> service.replaceSettings(user, request));
        verify(settingRepository, never()).deleteByUser(any());
    }

    private PersonalRecordSnapshot snapshot(PersonalRecordMetric metric, Exercise exercise, String load, String value) {
        PersonalRecordSnapshot snapshot = new PersonalRecordSnapshot();
        snapshot.setUser(user);
        snapshot.setSeriesKey(metric.name());
        snapshot.setDomain(metric.getDomain());
        snapshot.setMetric(metric);
        snapshot.setDirection(metric.getDirection());
        snapshot.setExercise(exercise);
        snapshot.setLoadKg(load == null ? null : new BigDecimal(load));
        snapshot.setValue(new BigDecimal(value));
        snapshot.setRecordDate(java.time.LocalDate.of(2026, 8, 8));
        snapshot.setSourceType(exercise == null ? PersonalRecordSourceType.WEIGHT : PersonalRecordSourceType.WORKOUT);
        snapshot.setSourceId(2L);
        return snapshot;
    }

    private Weight weight(Long id, String date, String value) {
        Weight weight = new Weight();
        weight.setId(id);
        weight.setMeasuredAt(OffsetDateTime.parse(date));
        weight.setWeight(new BigDecimal(value));
        weight.setFat(new BigDecimal(value).subtract(new BigDecimal("64")));
        weight.setFatPercentage(new BigDecimal(value).subtract(new BigDecimal("60")));
        weight.setMuscle(new BigDecimal("65"));
        weight.setMusclePercentage(new BigDecimal("82"));
        return weight;
    }

    private <T> List<T> toList(Iterable<T> values) {
        List<T> result = new java.util.ArrayList<>();
        values.forEach(result::add);
        return result;
    }

    private Workout workout(Long id, LocalDate date, Exercise exercise, int repetitions) {
        Workout workout = new Workout();
        workout.setId(id);
        workout.setWorkoutDate(date);
        WorkoutLine line = new WorkoutLine();
        line.setWorkout(workout);
        line.setExercise(exercise);
        line.setPosition(0);
        WorkoutSegment segment = new WorkoutSegment();
        segment.setWorkoutLine(line);
        segment.setPosition(0);
        segment.setRepetitions(repetitions);
        line.getSegments().add(segment);
        workout.getLines().add(line);
        return workout;
    }
}
