package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.domain.AccessRole;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.config.AppProperties;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.HistoryEventResponse;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.PersonalRecordSourceResponse;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.PersonalRecordSubjectResponse;
import com.jllado.weightcontrol.domain.BackPainEpisode;
import com.jllado.weightcontrol.domain.BackPainSeverity;
import com.jllado.weightcontrol.domain.BackRegion;
import com.jllado.weightcontrol.domain.BackSide;
import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.domain.DailyStatus;
import com.jllado.weightcontrol.domain.InAppNotification;
import com.jllado.weightcontrol.domain.PersonalRecordDirection;
import com.jllado.weightcontrol.domain.PersonalRecordDomain;
import com.jllado.weightcontrol.domain.PersonalRecordEventKind;
import com.jllado.weightcontrol.domain.PersonalRecordMetric;
import com.jllado.weightcontrol.domain.PersonalRecordSourceType;
import com.jllado.weightcontrol.domain.PersonalRecordUnit;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.RoutineCheckin;
import com.jllado.weightcontrol.domain.SavedWeeklySummary;
import com.jllado.weightcontrol.domain.Sickness;
import com.jllado.weightcontrol.domain.SicknessSeverity;
import com.jllado.weightcontrol.domain.SicknessType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutPlan;
import com.jllado.weightcontrol.domain.WorkoutPlanDay;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.domain.Exercise;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.ExerciseTrackingMode;
import com.jllado.weightcontrol.domain.Weight;
import com.jllado.weightcontrol.domain.WeeklyReflection;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.repository.BackPainEpisodeRepository;
import com.jllado.weightcontrol.repository.CoachingPlanRepository;
import com.jllado.weightcontrol.repository.DecisionOutcomeRepository;
import com.jllado.weightcontrol.repository.MoodRepository;
import com.jllado.weightcontrol.repository.RoutineCheckinRepository;
import com.jllado.weightcontrol.repository.RoutineRepository;
import com.jllado.weightcontrol.repository.SavedWeeklySummaryRepository;
import com.jllado.weightcontrol.repository.SicknessRepository;
import com.jllado.weightcontrol.repository.SleepRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.repository.WeeklyReflectionRepository;
import com.jllado.weightcontrol.repository.WeightRepository;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import com.jllado.weightcontrol.util.DateTimes;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.BackPainSummary;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class WeeklySummaryServiceTest {

    private UserRepository userRepository;
    private WeightRepository weightRepository;
    private BloodPressureRepository bloodPressureRepository;
    private MoodRepository moodRepository;
    private SleepRepository sleepRepository;
    private SicknessRepository sicknessRepository;
    private BackPainEpisodeRepository backPainEpisodeRepository;
    private CalorieService calorieService;
    private WorkoutRepository workoutRepository;
    private final com.jllado.weightcontrol.repository.WorkoutPlanRepository workoutPlans = mock(com.jllado.weightcontrol.repository.WorkoutPlanRepository.class);
    private DecisionOutcomeRepository decisionOutcomeRepository;
    private RoutineRepository routineRepository;
    private RoutineCheckinRepository routineCheckinRepository;
    private DailyStatusSnapshotService snapshotService;
    private PersonalRecordService personalRecordService;
    private WeeklySummaryMailSender mailSender;
    private InAppNotificationService notificationService;
    private PushNotificationService pushNotificationService;
    private SavedWeeklySummaryRepository savedSummaryRepository;
    private WeeklyReflectionRepository weeklyReflectionRepository;
    private CoachingPlanRepository coachingPlanRepository;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        weightRepository = mock(WeightRepository.class);
        bloodPressureRepository = mock(BloodPressureRepository.class);
        moodRepository = mock(MoodRepository.class);
        sleepRepository = mock(SleepRepository.class);
        sicknessRepository = mock(SicknessRepository.class);
        backPainEpisodeRepository = mock(BackPainEpisodeRepository.class);
        calorieService = mock(CalorieService.class);
        workoutRepository = mock(WorkoutRepository.class);
        decisionOutcomeRepository = mock(DecisionOutcomeRepository.class);
        routineRepository = mock(RoutineRepository.class);
        routineCheckinRepository = mock(RoutineCheckinRepository.class);
        snapshotService = mock(DailyStatusSnapshotService.class);
        personalRecordService = mock(PersonalRecordService.class);
        mailSender = mock(WeeklySummaryMailSender.class);
        notificationService = mock(InAppNotificationService.class);
        pushNotificationService = mock(PushNotificationService.class);
        savedSummaryRepository = mock(SavedWeeklySummaryRepository.class);
        weeklyReflectionRepository = mock(WeeklyReflectionRepository.class);
        coachingPlanRepository = mock(CoachingPlanRepository.class);
    }

    @Test
    void latestCompletedWeekAlwaysEndsOnThePreviousFriday() {
        WeeklySummaryService service = service(properties(true));

        assertEquals(LocalDate.of(2026, 8, 14), service.latestCompletedWeekEnd(user(), LocalDate.of(2026, 8, 15)));
        assertEquals(LocalDate.of(2026, 8, 14), service.latestCompletedWeekEnd(user(), LocalDate.of(2026, 8, 16)));
        assertEquals(LocalDate.of(2026, 8, 14), service.latestCompletedWeekEnd(user(), LocalDate.of(2026, 8, 21)));
    }

    @Test
    void outcomeWeekClosesOnlyAfterSundayInMadrid() {
        WeeklySummaryService service = service(properties(true));

        assertEquals(LocalDate.of(2026, 8, 7), service.latestClosedOutcomeWeekEnd(user(), LocalDate.of(2026, 8, 15)));
        assertEquals(LocalDate.of(2026, 8, 7), service.latestClosedOutcomeWeekEnd(user(), LocalDate.of(2026, 8, 16)));
        assertEquals(LocalDate.of(2026, 8, 14), service.latestClosedOutcomeWeekEnd(user(), LocalDate.of(2026, 8, 17)));
    }

    @Test
    void transitionReportUsesItsTwoDatesAndTheNextReportComparesWithTheClosedTransition() {
        User user = user();
        LocalDate monday = LocalDate.parse("2026-11-23");
        user.getPlanningWeekChanges().add(new com.jllado.weightcontrol.domain.PlanningWeekChange(user, monday));
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class))).thenAnswer(invocation -> status(invocation.getArgument(1)));
        var service = service(properties(true));
        var snapshot = service.preview(user, monday).snapshot();

        assertEquals(monday.minusDays(2), snapshot.periodStart());
        assertEquals(monday.minusDays(1), snapshot.periodEnd());
        assertTrue(snapshot.transition());
        var email = new WeeklySummaryEmailViewFactory().create(user, snapshot, null, "https://test.example");
        assertTrue(email.dateRange().startsWith("Transition period"));
        var followUp = email.visualSummary().overview().stream().filter(card -> card.key().equals("weekendWeight")).findFirst().orElseThrow();
        assertEquals("Follow-up weight", followUp.label());
        assertTrue(followUp.detail().contains("22 November 2026 – 24 November 2026"));
        assertEquals(monday.minusDays(1), snapshot.followUpStart());
        assertEquals(monday.plusDays(1), snapshot.followUpEnd());
        assertEquals(List.of("No weight measurement was recorded from 2026-11-22 through 2026-11-24.",
            "No blood pressure measurement was recorded from 2026-11-22 through 2026-11-24."), snapshot.warnings());
        assertEquals(2, snapshot.progress().currentPeriod().routineCompletion().days().size());
        assertEquals(monday.minusDays(3), service.latestClosedOutcomeWeekEnd(user, monday));
        assertEquals(monday.minusDays(1), service.latestClosedOutcomeWeekEnd(user, monday.plusDays(2)));

        var next = service.preview(user, monday.plusWeeks(1)).snapshot();
        assertFalse(next.transition());
        assertEquals(monday, next.periodStart());
        assertEquals(monday.plusDays(6), next.periodEnd());
        assertEquals(snapshot.periodStart(), next.progress().previousComparablePeriod().startDate());
        assertEquals(snapshot.periodEnd(), next.progress().previousComparablePeriod().endDate());
    }

    @Test
    void backPainSummaryCountsCheckInsEpisodesDaysSeverityAndLocations() {
        User user = user();
        LocalDate start = LocalDate.of(2026, 9, 19);
        LocalDate end = start.plusDays(6);
        when(backPainEpisodeRepository.findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, start, end))
            .thenReturn(List.of(
                backPainEpisode(start, BackPainSeverity.MILD, BackRegion.LOWER, BackSide.LEFT),
                backPainEpisode(start, BackPainSeverity.MODERATE, BackRegion.LOWER, BackSide.RIGHT),
                backPainEpisode(start.plusDays(2), BackPainSeverity.SEVERE, BackRegion.UPPER, BackSide.CENTER),
                backPainEpisode(start.plusDays(3), BackPainSeverity.NONE, null, null)
            ));

        BackPainSummary summary = service(properties(true)).backPainSummary(user, start, end);

        assertEquals(4, summary.checkInCount());
        assertEquals(3, summary.episodeCount());
        assertEquals(2, summary.painDayCount());
        assertEquals(java.util.Map.of(BackPainSeverity.MILD, 1, BackPainSeverity.MODERATE, 1, BackPainSeverity.SEVERE, 1), summary.episodesBySeverity());
        assertEquals(java.util.Map.of(BackRegion.LOWER, 2, BackRegion.UPPER, 1), summary.episodesByRegion());
        assertEquals(java.util.Map.of(BackSide.LEFT, 1, BackSide.RIGHT, 1, BackSide.CENTER, 1), summary.episodesBySide());
    }

    @Test
    void savedSnapshotComparesBackPainAgainstExactIndependentPeriods() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 10, 9);
        LocalDate periodStart = LocalDate.of(2026, 10, 3);
        LocalDate lastWeekStart = LocalDate.of(2026, 9, 26);
        LocalDate yearAgoStart = LocalDate.of(2025, 10, 4);
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(routineRepository.findByUserOrderByStartDateAsc(user)).thenReturn(List.of());
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of());
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of());
        when(moodRepository.findByUserAndMoodDateBetweenOrderByMoodDateAsc(eq(user), any(), any())).thenReturn(List.of());
        when(sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(eq(user), any(), any())).thenReturn(List.of());
        when(sicknessRepository.findByUserAndSicknessDateBetweenOrderBySicknessDateAsc(eq(user), any(), any())).thenReturn(List.of());
        when(calorieService.findBetween(eq(user), any(), any())).thenReturn(List.of());
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(eq(user), any(), any())).thenReturn(List.of());
        when(decisionOutcomeRepository.findByUserAndOutcomeDateBetweenOrderByOutcomeDateAscIdAsc(eq(user), any(), any())).thenReturn(List.of());
        when(coachingPlanRepository.findByUser(user)).thenReturn(Optional.empty());
        when(personalRecordService.improvedHistoryBetween(user, periodStart, friday)).thenReturn(List.of(
            new HistoryEventResponse(
                "exercise-record", PersonalRecordMetric.WORKOUT_HEAVIEST_LOAD, "Heaviest load", PersonalRecordDomain.WORKOUT,
                PersonalRecordDirection.MAXIMUM, PersonalRecordEventKind.IMPROVED, new BigDecimal("40"), null,
                PersonalRecordUnit.KG, friday.minusDays(2), true, new PersonalRecordSubjectResponse("EXERCISE", 10L, "Goblet squat"), null,
                new PersonalRecordSourceResponse(PersonalRecordSourceType.WORKOUT, 1L, 0, 0)
            ),
            new HistoryEventResponse(
                "body-record", PersonalRecordMetric.BODY_WEIGHT_MAXIMUM, "Highest weight", PersonalRecordDomain.BODY,
                PersonalRecordDirection.MAXIMUM, PersonalRecordEventKind.IMPROVED, new BigDecimal("70"), null,
                PersonalRecordUnit.KG, friday.minusDays(2), true, new PersonalRecordSubjectResponse("BODY", null, "Weight"), null,
                new PersonalRecordSourceResponse(PersonalRecordSourceType.WEIGHT, 2L, null, null)
            ),
            new HistoryEventResponse(
                "routine-record", PersonalRecordMetric.ROUTINE_BEST_STREAK_MAXIMUM, "Longest routine streak", PersonalRecordDomain.BEHAVIOR,
                PersonalRecordDirection.MAXIMUM, PersonalRecordEventKind.IMPROVED, new BigDecimal("12"), null,
                PersonalRecordUnit.DAYS, friday.minusDays(1), true, new PersonalRecordSubjectResponse("ROUTINE", 3L, "Evening stretch"), null,
                new PersonalRecordSourceResponse(PersonalRecordSourceType.ROUTINE_CHECKIN, 3L, null, null)
            )
        ));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(user, friday)).thenReturn(Optional.empty());
        when(savedSummaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(backPainEpisodeRepository.findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(eq(user), any(), any()))
            .thenAnswer(invocation -> {
                LocalDate start = invocation.getArgument(1);
                if (start.equals(periodStart)) {
                    return List.of(
                        backPainEpisode(periodStart, BackPainSeverity.MILD, BackRegion.LOWER, BackSide.LEFT),
                        backPainEpisode(periodStart.plusDays(1), BackPainSeverity.MODERATE, BackRegion.LOWER, BackSide.LEFT)
                    );
                }
                if (start.equals(lastWeekStart)) {
                    return List.of(
                        backPainEpisode(lastWeekStart, BackPainSeverity.NONE, null, null),
                        backPainEpisode(lastWeekStart.plusDays(1), BackPainSeverity.NONE, null, null)
                    );
                }
                if (start.equals(yearAgoStart)) {
                    return List.of(
                        backPainEpisode(yearAgoStart, BackPainSeverity.MODERATE, BackRegion.UPPER, BackSide.RIGHT),
                        backPainEpisode(yearAgoStart.plusDays(1), BackPainSeverity.MODERATE, BackRegion.UPPER, BackSide.RIGHT)
                    );
                }
                throw new AssertionError("Unexpected back-pain period start: " + start);
            });

        WeeklySummaryService service = service(properties(true));
        SavedWeeklySummary saved = service.createForFriday(user, friday, friday.plusDays(1));
        WeeklySummarySnapshot snapshot = service.readSnapshot(saved);
        WeeklySummaryEmailView.MetricCard backPain = new WeeklySummaryEmailViewFactory()
            .create(user, snapshot, null, "https://weight.example")
            .cardRows().stream()
            .flatMap(row -> java.util.stream.Stream.of(row.left(), row.right()))
            .filter(card -> card.label().equals("Back pain"))
            .findFirst().orElseThrow();

        assertEquals(14, snapshot.schemaVersion());
        assertEquals(periodStart.datesUntil(friday.plusDays(1)).toList(), snapshot.workoutTargets().schedule().unavailableDates());
        assertTrue(saved.getSnapshotJson().contains("\"subjectLabel\":\"Goblet squat\""));
        assertEquals(List.of("Heaviest load — Goblet squat", "Highest weight", "Longest routine streak — Evening stretch"),
            new WeeklySummaryEmailViewFactory().create(user, snapshot, null, "https://weight.example").records().stream()
                .map(WeeklySummaryEmailView.RecordView::label).toList());
        assertEquals("2 episodes · 2 days", backPain.value());
        assertEquals("2 episodes vs 0 last week · 2 check-ins", backPain.previousComparison().text());
        assertEquals(WeeklySummaryEmailView.ComparisonStatus.UNKNOWN, backPain.previousComparison().status());
        assertEquals("2 episodes vs 2 52 weeks ago · 2 check-ins", backPain.yearAgoComparison().text());
        assertEquals(WeeklySummaryEmailView.ComparisonStatus.UNKNOWN, backPain.yearAgoComparison().status());
        verify(backPainEpisodeRepository).findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, periodStart, friday);
        verify(backPainEpisodeRepository).findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, lastWeekStart, lastWeekStart.plusDays(6));
        verify(backPainEpisodeRepository).findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, yearAgoStart, yearAgoStart.plusDays(6));
    }

    @Test
    void backPainComparisonRequiresBaselineCheckInsAndTreatsObservedZeroAsKnown() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 10, 9);
        BackPainSummary summary = new BackPainSummary(2, 2, 2,
            java.util.Map.of(BackPainSeverity.MILD, 2),
            java.util.Map.of(BackRegion.LOWER, 2),
            java.util.Map.of(BackSide.LEFT, 2),
            new WeeklySummarySnapshot.BackPainPeriodSummary(0, 0),
            new WeeklySummarySnapshot.BackPainPeriodSummary(2, 0));
        WeeklySummarySnapshot snapshot = new WeeklySummarySnapshot(
            1, friday.minusDays(6), friday, new WeeklyMetricsCalculator().progress(user, friday, emptyInput()),
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), summary, List.of(), null, List.of(), List.of()
        );

        WeeklySummaryEmailView.MetricCard card = new WeeklySummaryEmailViewFactory()
            .create(user, snapshot, null, "https://weight.example")
            .cardRows().stream()
            .flatMap(row -> java.util.stream.Stream.of(row.left(), row.right()))
            .filter(value -> value.label().equals("Back pain"))
            .findFirst().orElseThrow();

        assertEquals("No data last week", card.previousComparison().text());
        assertEquals("2 episodes vs 0 52 weeks ago · 2 check-ins", card.yearAgoComparison().text());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void legacySnapshotWithoutBackPainBaselinesKeepsCurrentDetailsAndUnknownComparisons(int schemaVersion) throws Exception {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 10, 9);
        BackPainSummary backPain = new BackPainSummary(3, 2, 2,
            java.util.Map.of(BackPainSeverity.MILD, 2),
            java.util.Map.of(BackRegion.LOWER, 2),
            java.util.Map.of(BackSide.LEFT, 2));
        WeeklySummarySnapshot legacySnapshot = new WeeklySummarySnapshot(
            schemaVersion, friday.minusDays(6), friday, new WeeklyMetricsCalculator().progress(user, friday, emptyInput()),
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), backPain, List.of(), null, List.of(), List.of()
        );
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(legacySnapshot);
        ((ObjectNode) json.get("backPain")).remove(List.of("lastWeek", "yearAgo"));
        ((ObjectNode) json.get("outcomes")).remove(List.of("priorWeight", "priorBloodPressure"));
        SavedWeeklySummary saved = new SavedWeeklySummary();
        saved.setSnapshotJson(json.toString());

        WeeklySummarySnapshot snapshot = service(properties(true)).readSnapshot(saved);
        WeeklySummaryEmailView.MetricCard card = new WeeklySummaryEmailViewFactory()
            .create(user, snapshot, null, "https://weight.example")
            .cardRows().stream()
            .flatMap(row -> java.util.stream.Stream.of(row.left(), row.right()))
            .filter(value -> value.label().equals("Back pain"))
            .findFirst().orElseThrow();

        assertEquals(3, snapshot.backPain().checkInCount());
        assertEquals(schemaVersion, snapshot.schemaVersion());
        assertNull(snapshot.outcomes().priorWeight());
        assertNull(snapshot.outcomes().priorBloodPressure());
        assertEquals("2 episodes · 2 days", card.value());
        assertEquals("3 check-ins · Severity: Mild: 2 · Regions: Lower: 2 · Sides: Left: 2", card.detail());
        assertEquals("No data last week", card.previousComparison().text());
        assertEquals("No data 52 weeks ago", card.yearAgoComparison().text());
    }

    @Test
    void archiveReturnsPagedNewestFirstItemsAndPageMetadata() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 9, 25);
        SavedWeeklySummary summary = new SavedWeeklySummary();
        summary.setUser(user);
        summary.setFridayDate(friday);
        summary.setSnapshotJson("{\"periodStart\":\"2026-09-19\"}");
        summary.setCreatedAt(Instant.parse("2026-09-28T06:00:00Z"));
        Pageable expectedPage = PageRequest.of(1, 10, Sort.by(Sort.Order.desc("fridayDate"), Sort.Order.desc("id")));
        when(savedSummaryRepository.findByUserOrderByFridayDateDescIdDesc(eq(user), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(summary), expectedPage, 25));
        when(weeklyReflectionRepository.findByWeeklySummaryIn(List.of(summary))).thenReturn(List.of());

        var response = service(properties(true)).archive(user, 1, 10, null);

        assertEquals(List.of(friday), response.items().stream().map(item -> item.fridayDate()).toList());
        assertEquals(1, response.page());
        assertEquals(10, response.size());
        assertEquals(25, response.totalElements());
        assertEquals(3, response.totalPages());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(savedSummaryRepository).findByUserOrderByFridayDateDescIdDesc(eq(user), pageable.capture());
        assertEquals(expectedPage, pageable.getValue());
    }

    @Test
    void archiveFindsThePageContainingAnOffPageDeepLink() {
        User user = user();
        LocalDate selectedFriday = LocalDate.of(2026, 4, 10);
        when(savedSummaryRepository.existsByUserAndFridayDate(user, selectedFriday)).thenReturn(true);
        when(savedSummaryRepository.countByUserAndFridayDateAfter(user, selectedFriday)).thenReturn(24L);
        Pageable expectedPage = PageRequest.of(2, 10, Sort.by(Sort.Order.desc("fridayDate"), Sort.Order.desc("id")));
        when(savedSummaryRepository.findByUserOrderByFridayDateDescIdDesc(eq(user), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(), expectedPage, 25));

        var response = service(properties(true)).archive(user, 0, 10, selectedFriday);

        assertEquals(2, response.page());
        assertEquals(25, response.totalElements());
        verify(savedSummaryRepository).countByUserAndFridayDateAfter(user, selectedFriday);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(savedSummaryRepository).findByUserOrderByFridayDateDescIdDesc(eq(user), pageable.capture());
        assertEquals(expectedPage, pageable.getValue());
    }

    @Test
    void archiveRejectsOutOfBoundsPageAndPageSize() {
        WeeklySummaryService service = service(properties(true));
        User user = user();

        assertThrows(BadRequestException.class, () -> service.archive(user, -1, 10, null));
        assertThrows(BadRequestException.class, () -> service.archive(user, 0, 101, null));
        verifyNoInteractions(savedSummaryRepository);
    }

    @ParameterizedTest
    @CsvSource({"2026-08-14,2026-08-07", "2026-08-15,2026-08-14", "2026-08-16,2026-08-14", "2026-08-17,2026-08-14"})
    void latestPreviewAndCreationSelectTheLatestCompletedWeek(String todayValue, String fridayValue) {
        User user = user();
        LocalDate today = LocalDate.parse(todayValue);
        LocalDate friday = LocalDate.parse(fridayValue);
        WeeklySummaryService service = service(properties(true));
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var preview = service.preview(user, today);
        assertEquals(friday, preview.fridayDate());
        assertEquals(friday.minusDays(6), preview.periodStart());
        assertEquals(true, preview.canCreate());
        assertEquals(false, preview.alreadySaved());
        var created = service.createLatest(user, today);
        assertEquals(friday, created.fridayDate());
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode previewEvidence = mapper.valueToTree(preview.snapshot());
        ObjectNode createdEvidence = mapper.valueToTree(created.snapshot());
        ((ObjectNode) previewEvidence.path("emailGoals")).remove("capturedAt");
        ((ObjectNode) createdEvidence.path("emailGoals")).remove("capturedAt");
        assertEquals(previewEvidence, createdEvidence);
        assertNotNull(created.snapshot().emailGoals().capturedAt());
        ArgumentCaptor<SavedWeeklySummary> saved = ArgumentCaptor.forClass(SavedWeeklySummary.class);
        verify(savedSummaryRepository).save(saved.capture());
        assertEquals(friday, saved.getValue().getFridayDate());
        verifyNoInteractions(mailSender);
    }

    @Test
    void weeklyReflectionKeepsMovedAndOutstandingSessionsAfterPlanAndHistoryChange() throws Exception {
        var user = user();
        var friday = LocalDate.parse("2026-11-27");
        var saturday = friday.minusDays(6);
        var plan = new WorkoutPlan();
        plan.setStartDate(saturday);
        plan.setReviewDate(friday);
        plan.setCreatedAt(saturday.minusDays(1).atStartOfDay(DateTimes.USER_ZONE).toInstant());
        plan.setUpdatedAt(plan.getCreatedAt());
        var sauna = new WorkoutPlanDay.Session("Sauna", null, List.of(), true, List.of(10));
        var early = new WorkoutPlanDay.Session("Early sauna", null, List.of(), true, List.of(8));
        var introduced = new WorkoutPlanDay.Session("Introduced sauna", null, List.of(), true, List.of(12));
        plan.setDays(saturday.datesUntil(friday.plusDays(1)).map(date -> {
            var sessions = date.equals(saturday) ? List.of(sauna, sauna) : date.equals(friday) ? List.of(early) : List.<WorkoutPlanDay.Session>of();
            return new WorkoutPlanDay(date.getDayOfWeek(), sessions.isEmpty(), sessions);
        }).toList());
        plan.getPreviousVersions().add(plan.currentVersion());
        plan.setUpdatedAt(friday.minusDays(1).atTime(10, 0).atZone(DateTimes.USER_ZONE).toInstant());
        plan.setDays(plan.getDays().stream().map(day -> day.day() == friday.getDayOfWeek()
            ? new WorkoutPlanDay(day.day(), false, "Updated note", List.of(early, introduced)) : day).toList());
        when(workoutPlans.findAssessmentCandidates(eq(user), eq(friday), any(), any())).thenReturn(List.of(plan));

        var moved = new Workout();
        moved.setWorkoutDate(friday);
        moved.setPlannedSessionName(sauna.name());
        moved.setSaunaSession(true);
        moved.setPlannedSaunaRoundsMinutes(sauna.saunaRoundsMinutes());
        moved.setSaunaRoundsMinutes(List.of(5));
        var previousWeek = new Workout();
        previousWeek.setWorkoutDate(saturday.minusDays(1));
        previousWeek.setSaunaSession(true);
        previousWeek.setSaunaRoundsMinutes(List.of(10));
        var monday = saturday.plusDays(2);
        var earlyWorkouts = List.of(early, introduced).stream().map(session -> {
            var workout = new Workout();
            workout.setWorkoutDate(monday);
            workout.setPlannedSessionName(session.name());
            workout.setSaunaSession(true);
            workout.setPlannedSaunaRoundsMinutes(session.saunaRoundsMinutes());
            workout.setSaunaRoundsMinutes(session.saunaRoundsMinutes());
            return workout;
        }).toList();
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(eq(user), any(), eq(friday)))
            .thenReturn(List.of(previousWeek, earlyWorkouts.getFirst(), earlyWorkouts.getLast(), moved));
        when(snapshotService.getReadOnly(eq(user), any())).thenAnswer(call -> status(call.getArgument(1)));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        var summaries = service(properties(true));
        var saved = summaries.createForFriday(user, friday, friday.plusDays(1));
        when(savedSummaryRepository.findByUserAndFridayDate(user, friday)).thenReturn(Optional.of(saved));
        var reflections = new WeeklyReflectionService(savedSummaryRepository, weeklyReflectionRepository, summaries,
            properties(true), null, null);
        plan.setDays(List.of());
        moved.setSaunaRoundsMinutes(List.of(10));
        clearInvocations(workoutPlans, workoutRepository);

        var schedule = reflections.getContext(user, friday).summary().workoutTargets().schedule();
        assertEquals(List.of(new WorkoutWeekAllocation.CreditedSession(friday, monday, 1, "Early sauna", 100),
            new WorkoutWeekAllocation.CreditedSession(saturday, friday, 1, "Sauna", 50)), schedule.credited());
        assertEquals(List.of(new WorkoutWeekAllocation.OutstandingSession(saturday, 2, "Sauna"),
            new WorkoutWeekAllocation.OutstandingSession(friday, 2, "Introduced sauna")), schedule.outstanding());
        assertFalse(saved.getSnapshotJson().contains("knownSince"));
        assertTrue(schedule.unavailableDates().isEmpty());

        var mapper = new ObjectMapper().findAndRegisterModules();
        var legacy = (ObjectNode) mapper.readTree(saved.getSnapshotJson());
        legacy.put("schemaVersion", 12);
        ((ObjectNode) legacy.get("workoutTargets")).remove("schedule");
        saved.setSnapshotJson(legacy.toString());
        assertNull(reflections.getContext(user, friday).summary().workoutTargets().schedule());
        assertEquals(legacy.toString(), saved.getSnapshotJson());
        verifyNoInteractions(workoutPlans, workoutRepository);
    }

    @Test
    void capturedWorkoutActivitySurvivesHistoryChangesAndLegacyFieldsRemainUnknown() throws Exception {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 8, 14);
        WeeklySummaryService service = service(properties(true));
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class))).thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Exercise exercise = new Exercise();
        exercise.setExerciseType(ExerciseType.TRAINING);
        exercise.setTrackingMode(ExerciseTrackingMode.CARDIO);
        WorkoutSegment segment = new WorkoutSegment();
        segment.setDurationSeconds(90);
        WorkoutLine line = new WorkoutLine();
        line.setExercise(exercise);
        line.setSegments(List.of(segment));
        Workout recorded = new Workout();
        recorded.setWorkoutDate(friday);
        recorded.setLines(List.of(line));
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(eq(user), any(), eq(friday))).thenReturn(List.of(recorded));
        SavedWeeklySummary saved = service.createForFriday(user, friday, friday.plusDays(1));
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = (ObjectNode) mapper.readTree(saved.getSnapshotJson());
        assertEquals(0, json.at("/progress/currentPeriod/workouts/strengthSessionCount").asInt(-1));
        assertEquals(true, json.at("/progress/currentPeriod/workouts/cardioDurationComplete").asBoolean(false));
        String captured = saved.getSnapshotJson();
        segment.setDurationSeconds(600);
        exercise.setTrackingMode(ExerciseTrackingMode.SECONDS);
        clearInvocations(workoutRepository);
        var original = service.readSnapshot(saved);
        assertEquals(captured, saved.getSnapshotJson());
        assertEquals(90, mapper.valueToTree(original).at("/progress/currentPeriod/workouts/activeCardioSeconds").asInt(-1));
        assertEquals(1, mapper.valueToTree(original).at("/progress/currentPeriod/workouts/cardioSessionCount").asInt(-1));
        for (String period : List.of("currentPeriod", "previousComparablePeriod", "yearAgoComparablePeriod")) {
            ObjectNode workout = (ObjectNode) json.at("/progress/" + period + "/workouts");
            workout.remove(List.of("strengthSessionCount", "cardioSessionCount", "stretchingSessionCount", "activeCardioSeconds", "cardioDurationComplete"));
        }
        saved.setSnapshotJson(json.toString());
        var legacy = service.readSnapshot(saved);
        assertTrue(mapper.valueToTree(legacy).at("/progress/currentPeriod/workouts/strengthSessionCount").isNull());
        assertEquals(json.toString(), saved.getSnapshotJson());
        verifyNoInteractions(workoutRepository);
    }

    @Test
    void reminderPreviewUsesItsFridayInsteadOfTheNewerLatestWeek() {
        User user = user();
        LocalDate reminderFriday = LocalDate.of(2026, 8, 14);
        WeeklySummaryService service = service(properties(true));
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));

        var preview = service.previewForFriday(user, reminderFriday, LocalDate.of(2026, 8, 25));

        assertEquals(reminderFriday, preview.fridayDate());
        assertEquals(reminderFriday.minusDays(6), preview.periodStart());
        assertTrue(preview.canCreate());
    }

    @ParameterizedTest
    @CsvSource({"2026-08-14,2026-08-07", "2026-08-15,2026-08-14", "2026-08-16,2026-08-14", "2026-08-17,2026-08-14"})
    void repeatedLatestPreviewAndCreationOpenTheImmutableExistingWeek(String todayValue, String fridayValue) {
        User user = user();
        LocalDate today = LocalDate.parse(todayValue);
        LocalDate friday = LocalDate.parse(fridayValue);
        WeeklySummaryService service = service(properties(true));
        var rows = new HashMap<LocalDate, SavedWeeklySummary>();
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.findByUserAndFridayDate(eq(user), any()))
            .thenAnswer(invocation -> Optional.ofNullable(rows.get(invocation.getArgument(1))));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(eq(user), any()))
            .thenAnswer(invocation -> Optional.ofNullable(rows.get(invocation.getArgument(1))));
        when(savedSummaryRepository.save(any())).thenAnswer(invocation -> {
            SavedWeeklySummary saved = invocation.getArgument(0);
            rows.put(saved.getFridayDate(), saved);
            return saved;
        });
        var original = service.createLatest(user, today);
        String originalJson = rows.get(friday).getSnapshotJson();
        clearInvocations(snapshotService);
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(weight(friday, "65.00")));

        var preview = service.preview(user, today);
        assertEquals(friday, preview.fridayDate());
        assertEquals(false, preview.canCreate());
        assertEquals(true, preview.alreadySaved());
        assertEquals(original.snapshot(), preview.snapshot());
        assertEquals(original, service.createLatest(user, today));
        assertEquals(originalJson, rows.get(friday).getSnapshotJson());
        verify(savedSummaryRepository, times(1)).save(any());
        verifyNoInteractions(snapshotService, mailSender);
    }

    @ParameterizedTest
    @CsvSource({"2026-08-13", "2026-08-14"})
    void explicitCreationRejectsWeeksBeforeFridayHasEnded(String todayValue) {
        WeeklySummaryService service = service(properties(true));

        assertThrows(BadRequestException.class,
            () -> service.createForFriday(user(), LocalDate.of(2026, 8, 14), LocalDate.parse(todayValue)));

        verifyNoInteractions(userRepository, savedSummaryRepository, snapshotService, mailSender);
    }

    @ParameterizedTest
    @CsvSource({"2026-08-14,2026-08-07", "2026-08-15,2026-08-14", "2026-08-16,2026-08-14", "2026-08-17,2026-08-14"})
    void manualEmailSendsTheLatestCompletedWeek(String todayValue, String fridayValue) throws Exception {
        User user = user();
        LocalDate today = LocalDate.parse(todayValue);
        LocalDate friday = LocalDate.parse(fridayValue);
        WeeklySummarySnapshot snapshot = new WeeklySummarySnapshot(1, friday.minusDays(6), friday,
            null, new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(), null, List.of(), List.of("Original evidence"));
        SavedWeeklySummary saved = new SavedWeeklySummary();
        saved.setUser(user);
        Instant scheduledAt = Instant.parse("2026-08-17T06:00:00Z");
        saved.setScheduledEmailedAt(scheduledAt);
        saved.setFridayDate(friday);
        saved.setSnapshotJson(new ObjectMapper().findAndRegisterModules().writeValueAsString(snapshot));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(user, friday)).thenReturn(Optional.of(saved));
        WeeklySummaryService service = service(properties(true));

        try (var dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            dates.when(() -> LocalDate.now(DateTimes.USER_ZONE)).thenReturn(today);
            service.send(user);
            service.send(user);
        }

        verify(mailSender, times(2)).send(user, snapshot, null, null);
        assertEquals(scheduledAt, saved.getScheduledEmailedAt());
        verify(savedSummaryRepository, times(2)).findByUserAndFridayDateForUpdate(user, friday);
        verifyNoInteractions(snapshotService);
    }

    @Test
    void saturdaySnapshotAndReflectionAreReusedForMondayEmailAfterSundayReadings() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 10, 9);
        WeeklySummaryService service = service(properties(true));
        when(snapshotService.getReadOnly(eq(user), any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        SavedWeeklySummary saved = service.createForFriday(user, friday, friday.plusDays(1));
        WeeklySummarySnapshot original = service.readSnapshot(saved);
        String originalJson = saved.getSnapshotJson();
        WeeklyReflection reflection = new WeeklyReflection();
        reflection.setWeeklySummary(saved);
        reflection.setSummary("Weekend review prepared before Monday.");
        reflection.setNextWeekActions(List.of("Next week action"));
        reflection.setBodyCompositionNextAction("Body action");
        reflection.setBloodPressureNextAction("Blood pressure action");
        reflection.setRoutinesNextAction("Routine action");
        reflection.setNutritionNextAction("Nutrition action");
        reflection.setTrainingRecoveryNextAction("Training action");
        reflection.setGoalProgressNextAction("Goal action");
        when(savedSummaryRepository.findByUserAndFridayDate(user, friday)).thenReturn(Optional.of(saved));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(user, friday)).thenReturn(Optional.of(saved));
        when(weeklyReflectionRepository.findByWeeklySummary(saved)).thenReturn(Optional.of(reflection));
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(weight(friday.plusDays(2), "65.00")));
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(bloodPressureAt(friday.plusDays(2), 8, 118, 78)));
        clearInvocations(snapshotService, weightRepository, bloodPressureRepository);

        assertEquals(original, service.preview(user, friday.plusDays(2)).snapshot());
        assertEquals(original, service.createLatest(user, friday.plusDays(2)).snapshot());
        LocalDate monday = friday.plusDays(3);
        try (var dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            dates.when(() -> LocalDate.now(DateTimes.USER_ZONE)).thenReturn(monday);
            service.send(user);
        }

        assertEquals(originalJson, saved.getSnapshotJson());
        verify(savedSummaryRepository, times(1)).save(any());
        verify(mailSender).send(user, original, reflection, null);
        verifyNoInteractions(snapshotService, weightRepository, bloodPressureRepository);
    }

    @ParameterizedTest
    @CsvSource({
        "2026-10-09T21:59:59Z,2026-10-02",
        "2026-10-09T22:00:00Z,2026-10-09",
        "2026-03-28T23:30:00Z,2026-03-27",
        "2026-03-29T01:30:00Z,2026-03-27",
        "2026-10-25T00:30:00Z,2026-10-23",
        "2026-10-25T01:30:00Z,2026-10-23"
    })
    void archiveEligibilityUsesMadridSaturdayBoundaryAcrossClockChanges(String instantValue, String fridayValue) {
        User user = user();
        WeeklySummaryService service = service(properties(true));
        LocalDate today = Instant.parse(instantValue).atZone(DateTimes.USER_ZONE).toLocalDate();
        when(savedSummaryRepository.findByUserOrderByFridayDateDescIdDesc(eq(user), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of()));

        try (var dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            dates.when(() -> LocalDate.now(DateTimes.USER_ZONE)).thenReturn(today);
            assertEquals(LocalDate.parse(fridayValue), service.archive(user, 0, 10, null).latestEligibleFriday());
        }
    }

    @Test
    void autumnClockChangeKeepsSundayOutcomesInTheCorrectMadridWeek() {
        WeeklySummaryService service = service(properties(true));
        User user = user();
        LocalDate friday = LocalDate.of(2026, 10, 23);
        LocalDate sunday = friday.plusDays(2);
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(weightAt(sunday, 3, "69.1")));
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(bloodPressureAt(sunday, 3, 118, 78)));

        WeeklySummarySnapshot.OutcomeMeasurements outcomes = service.outcomeMeasurements(user, friday);

        assertEquals(LocalDate.of(2026, 10, 16), service.latestClosedOutcomeWeekEnd(user(), LocalDate.of(2026, 10, 25)));
        assertEquals(friday, service.latestClosedOutcomeWeekEnd(user(), LocalDate.of(2026, 10, 26)));
        assertEquals(sunday, outcomes.weight().measuredDate());
        assertEquals(sunday, outcomes.bloodPressure().measuredDate());
    }

    @Test
    void weekendOutcomesChooseLatestFridayWeightAndSaturdayBloodPressureIndependently() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 8, 14);
        Weight earlyFriday = weightAt(friday, 8, "70.0");
        Weight latestFriday = weightAt(friday, 20, "69.7");
        BloodPressure earlySaturday = bloodPressureAt(friday.plusDays(1), 8, 122, 82);
        BloodPressure latestSaturday = bloodPressureAt(friday.plusDays(1), 22, 120, 80);
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(earlyFriday, latestFriday, weightAt(friday.plusDays(1), 8, "69.5")));
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(earlySaturday, latestSaturday, bloodPressureAt(friday.plusDays(2), 8, 119, 79)));

        WeeklySummarySnapshot.OutcomeMeasurements outcomes = service(properties(true)).outcomeMeasurements(user, friday);

        assertEquals(friday, outcomes.weight().measuredDate());
        assertEquals(new BigDecimal("69.7"), outcomes.weight().weightKg());
        assertEquals(friday.plusDays(1), outcomes.bloodPressure().measuredDate());
        assertEquals(120, outcomes.bloodPressure().systolic());
        assertEquals(80, outcomes.bloodPressure().diastolic());
    }

    @Test
    void absentFollowUpsWithNoEarlierReadingsHaveNoContext() {
        var outcomes = service(properties(true)).outcomeMeasurements(user(), LocalDate.of(2026, 8, 14));
        assertEquals(new WeeklySummarySnapshot.OutcomeMeasurements(null, null, null, null), outcomes);
    }

    @Test
    void missingWeightGetsPriorContextAlongsideAnObservedBloodPressure() {
        User user = user();
        LocalDate end = LocalDate.of(2026, 8, 14);
        LocalDate priorDate = end.minusDays(5);
        var start = DateTimes.startOfDay(end);
        var cutoff = DateTimes.startOfDay(end.plusDays(3));
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, start, cutoff))
            .thenReturn(List.of(bloodPressure(end.plusDays(1), 123, 79)));
        when(weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, start))
            .thenReturn(Optional.of(weight(priorDate, "73.2")));

        var outcomes = service(properties(true)).outcomeMeasurements(user, end);

        assertNull(outcomes.weight());
        assertEquals(new WeeklySummarySnapshot.PriorWeightMeasurement(priorDate, new BigDecimal("73.2")), outcomes.priorWeight());
        assertEquals(end.plusDays(1), outcomes.bloodPressure().measuredDate());
        assertNull(outcomes.priorBloodPressure());
    }

    @Test
    void missingBloodPressureGetsPriorContextAlongsideAnObservedWeight() {
        User user = user();
        LocalDate end = LocalDate.of(2026, 8, 14);
        LocalDate priorDate = end.minusDays(5);
        var start = DateTimes.startOfDay(end);
        var cutoff = DateTimes.startOfDay(end.plusDays(3));
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, start, cutoff))
            .thenReturn(List.of(weight(end, "73.8")));
        when(bloodPressureRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, start))
            .thenReturn(Optional.of(bloodPressure(priorDate, 118, 76)));

        var outcomes = service(properties(true)).outcomeMeasurements(user, end);

        assertNull(outcomes.bloodPressure());
        assertEquals(new WeeklySummarySnapshot.BloodPressureMeasurement(priorDate, 118, 76), outcomes.priorBloodPressure());
        assertEquals(end, outcomes.weight().measuredDate());
        assertNull(outcomes.priorWeight());
    }

    @Test
    void weeklyReportEvidenceDeduplicatesWeeksAndKeepsActualDates() {
        User user = user();
        LocalDate start = LocalDate.of(2026, 8, 8);
        Routine weekly = routine(user, start, "Check weight");
        weekly.setCadence(com.jllado.weightcontrol.domain.RoutineCadence.WEEKLY);
        when(routineRepository.findByUserOrderByStartDateAsc(user)).thenReturn(List.of(weekly));
        when(routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(eq(weekly), any(), any()))
            .thenReturn(List.of(checkin(weekly, start, 8), checkin(weekly, start.plusDays(2), 9)));
        var result = service(properties(true)).weeklyRoutineProgress(user, start, start.plusDays(6)).getFirst();
        assertEquals(1, result.completedWeeks());
        assertEquals(1, result.eligibleWeeks());
        assertEquals(new BigDecimal("100.00"), result.percentage());
        assertEquals(List.of(start, start.plusDays(2)), result.checkinDates());
    }

    @Test
    void weeklyRoutinesDoNotEnterDailyReportOpportunities() {
        User user = user();
        LocalDate start = LocalDate.of(2026, 8, 8);
        Routine weekly = routine(user, start, "Check weight");
        weekly.setCadence(com.jllado.weightcontrol.domain.RoutineCadence.WEEKLY);
        when(routineRepository.findByUserOrderByStartDateAsc(user)).thenReturn(List.of(weekly));
        assertEquals(List.of(), service(properties(true)).routineProgress(user, start, start.plusDays(6)));
    }

    @Test
    void routineProgressCountsDistinctEligibleLocalDaysAndRetainsExactlySixtyPercent() {
        User user = user();
        LocalDate start = LocalDate.of(2026, 8, 8);
        Routine atSixtyPercent = routine(user, start.plusDays(2), "60% routine");
        Routine belowSixtyPercent = routine(user, start.plusDays(2), "Below 60% routine");
        Routine startsAfterWeek = routine(user, start.plusDays(7), "No opportunities");
        when(routineRepository.findByUserOrderByStartDateAsc(user)).thenReturn(List.of(atSixtyPercent, belowSixtyPercent, startsAfterWeek));
        when(routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(eq(atSixtyPercent), any(), any()))
            .thenReturn(List.of(checkin(atSixtyPercent, start.plusDays(2), 8), checkin(atSixtyPercent, start.plusDays(2), 20), checkin(atSixtyPercent, start.plusDays(3), 8), checkin(atSixtyPercent, start.plusDays(4), 8)));
        when(routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(eq(belowSixtyPercent), any(), any()))
            .thenReturn(List.of(checkin(belowSixtyPercent, start.plusDays(2), 8), checkin(belowSixtyPercent, start.plusDays(2), 20), checkin(belowSixtyPercent, start.plusDays(3), 8)));

        List<WeeklySummarySnapshot.RoutineProgress> routines = service(properties(true)).routineProgress(user, start, start.plusDays(6));

        assertEquals(2, routines.size());
        assertEquals(5, routines.get(0).eligibleDays());
        assertEquals(3, routines.get(0).completedDays());
        assertEquals(new BigDecimal("60.00"), routines.get(0).percentage());
        assertEquals(2, routines.get(1).completedDays());
        assertEquals(new BigDecimal("40.00"), routines.get(1).percentage());
    }

    @Test
    void repeatedSummaryCreationReturnsTheExistingImmutableSnapshot() {
        User user = user();
        LocalDate friday = LocalDate.of(2026, 8, 14);
        SavedWeeklySummary existing = new SavedWeeklySummary();
        existing.setUser(user);
        existing.setFridayDate(friday);
        existing.setSnapshotJson("{\"original\":true}");
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(user, friday)).thenReturn(Optional.of(existing));

        WeeklySummaryService.CreationResult result = service(properties(true)).createForFridayIfMissing(user, friday, LocalDate.of(2026, 8, 17));

        assertEquals(existing, result.summary());
        assertEquals(false, result.created());
        assertEquals("{\"original\":true}", result.summary().getSnapshotJson());
        verifyNoInteractions(mailSender);
    }

    @Test
    void progressBuildsCurrentPreviousAndYearAgoSaturdayToFridayWeeks() {
        User user = user();
        LocalDate end = LocalDate.of(2026, 8, 14);
        when(snapshotService.getReadOnly(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(LocalDate.class)))
            .thenAnswer(invocation -> status(invocation.getArgument(1)));
        when(routineRepository.findByUserOrderByStartDateAsc(user)).thenReturn(List.of());
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
            .thenReturn(List.of(weight(end, "68.50")));
        when(bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
            .thenReturn(List.of(bloodPressure(end, 120, 80)));
        when(moodRepository.findByUserAndMoodDateBetweenOrderByMoodDateAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        Sickness cold = new Sickness();
        cold.setUser(user);
        cold.setSicknessDate(end.minusDays(1));
        cold.setType(SicknessType.COLD);
        cold.setSeverity(SicknessSeverity.LOW);
        when(sicknessRepository.findByUserAndSicknessDateBetweenOrderBySicknessDateAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of(cold));
        when(calorieService.findBetween(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(decisionOutcomeRepository.findByUserAndOutcomeDateBetweenOrderByOutcomeDateAscIdAsc(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        WeeklyMetrics.Progress progress = service(properties(true)).previewForFriday(user, end, end.plusDays(1)).snapshot().progress();

        assertEquals(LocalDate.of(2026, 8, 8), progress.currentPeriod().startDate());
        assertEquals(LocalDate.of(2026, 8, 1), progress.previousComparablePeriod().startDate());
        assertEquals(LocalDate.of(2025, 8, 9), progress.yearAgoComparablePeriod().startDate());
        assertEquals(7, progress.currentPeriod().routineCompletion().days().size());
        assertEquals(new BigDecimal("68.50"), progress.currentPeriod().weight().weightKg());
        assertEquals(new BigDecimal("120.00"), progress.currentPeriod().bloodPressure().systolic());
        assertEquals(1L, progress.currentPeriod().sicknessesByType().get("COLD"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void savedWeeklyWeightHistoryUsesTheOwnerReadingBeforeTheActualPeriodStart(boolean hasHistory) {
        User user = user();
        LocalDate start = LocalDate.parse("2026-11-23");
        user.getPlanningWeekChanges().add(new com.jllado.weightcontrol.domain.PlanningWeekChange(user, start));
        LocalDate end = start.plusDays(6);
        LocalDate measuredDate = LocalDate.parse("2025-01-03");
        when(snapshotService.getReadOnly(eq(user), any())).thenAnswer(call -> status(call.getArgument(1)));
        when(weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(eq(user), any(), any()))
            .thenReturn(List.of(weightAt(start, 0, "72.00")));
        when(weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(start)))
            .thenReturn(hasHistory ? Optional.of(weight(measuredDate, "69.80")) : Optional.empty());
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(savedSummaryRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        var service = service(properties(true));

        var saved = service.createForFriday(user, end, end.plusDays(1));
        when(weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(start)))
            .thenReturn(Optional.of(weight(start.minusWeeks(2), "75.00")));
        clearInvocations(weightRepository);
        var snapshot = service.readSnapshot(saved);

        assertEquals(new BigDecimal("72.00"), snapshot.progress().currentPeriod().weight().weightKg());
        assertNull(snapshot.progress().previousComparablePeriod().weight());
        assertNotNull(snapshot.weeklyWeightHistory());
        assertEquals(hasHistory ? new WeeklySummarySnapshot.PriorWeightMeasurement(measuredDate, new BigDecimal("69.80")) : null,
            snapshot.weeklyWeightHistory().priorWeight());
        verifyNoInteractions(weightRepository);
    }

    @ParameterizedTest
    @CsvSource({"2026-11-07,true", "2026-11-21,false", "2026-11-25,false"})
    void legacyFollowUpContextOnlyEstablishesAnEarlierWeeklyWeightBeforeTheStart(LocalDate measuredDate, boolean earlier) throws Exception {
        LocalDate start = LocalDate.parse("2026-11-21");
        var prior = new WeeklySummarySnapshot.PriorWeightMeasurement(measuredDate, new BigDecimal("69.80"));
        var outcomes = new WeeklySummarySnapshot.OutcomeMeasurements(null, null, prior, null);
        var legacy = new WeeklySummarySnapshot(13, start, start.plusDays(6), null, outcomes, List.of(), null, List.of(), List.of());
        ObjectNode json = new ObjectMapper().findAndRegisterModules().valueToTree(legacy);
        json.remove("weeklyWeightHistory");
        var saved = new SavedWeeklySummary();
        saved.setSnapshotJson(json.toString());

        var history = service(properties(true)).readSnapshot(saved).weeklyWeightHistory();

        if (earlier) {
            assertEquals(measuredDate, history.priorWeight().measuredDate());
            assertEquals(0, prior.weightKg().compareTo(history.priorWeight().weightKg()));
        } else {
            assertNull(history);
        }
        assertEquals(json.toString(), saved.getSnapshotJson());
        verifyNoInteractions(weightRepository);
    }

    @Test
    void latestMeasurementsUseCurrentReadingsAndHistoricalPeriodEndSnapshots() {
        User user = user();
        LocalDate end = LocalDate.of(2026, 8, 14);
        WeeklyMetrics.Progress progress = new WeeklyMetricsCalculator().progress(user, end, emptyInput());
        Weight currentWeight = weight(LocalDate.of(2026, 8, 16), "70.10");
        Weight previousWeight = weight(LocalDate.of(2026, 7, 29), "68.90");
        Weight yearAgoWeight = weight(LocalDate.of(2025, 7, 1), "72.00");
        BloodPressure currentBloodPressure = bloodPressure(LocalDate.of(2026, 8, 16), 121, 81);
        BloodPressure previousBloodPressure = bloodPressure(LocalDate.of(2026, 7, 30), 126, 84);
        BloodPressure yearAgoBloodPressure = bloodPressure(LocalDate.of(2025, 7, 2), 130, 86);
        when(weightRepository.findFirstByUserOrderByMeasuredAtDesc(user)).thenReturn(Optional.of(currentWeight));
        when(weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(LocalDate.of(2026, 8, 8))))
            .thenReturn(Optional.of(previousWeight));
        when(weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(LocalDate.of(2025, 8, 16))))
            .thenReturn(Optional.of(yearAgoWeight));
        when(bloodPressureRepository.findFirstByUserOrderByMeasuredAtDesc(user)).thenReturn(Optional.of(currentBloodPressure));
        when(bloodPressureRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(LocalDate.of(2026, 8, 8))))
            .thenReturn(Optional.of(previousBloodPressure));
        when(bloodPressureRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, DateTimes.startOfDay(LocalDate.of(2025, 8, 16))))
            .thenReturn(Optional.of(yearAgoBloodPressure));

        WeeklySummaryMeasurements measurements = service(properties(true)).latestMeasurements(user, progress);

        assertEquals(currentWeight, measurements.currentPeriod().weight());
        assertEquals(previousWeight, measurements.previousComparablePeriod().weight());
        assertEquals(yearAgoWeight, measurements.yearAgoComparablePeriod().weight());
        assertEquals(currentBloodPressure, measurements.currentPeriod().bloodPressure());
        assertEquals(previousBloodPressure, measurements.previousComparablePeriod().bloodPressure());
        assertEquals(yearAgoBloodPressure, measurements.yearAgoComparablePeriod().bloodPressure());
    }

    @Test
    void configurationHidesRecipientAndScheduleUpdateRejectsOtherAccounts() {
        User other = user();
        other.setEmail("other@example.com");
        WeeklySummaryService service = service(properties(true));
        var config = service.config(other);
        assertEquals(false, config.canSend());
        assertEquals(null, config.recipientEmail());
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.updateDeliverySchedule(other,
            new com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryScheduleRequest(java.time.DayOfWeek.TUESDAY, java.time.LocalTime.of(8, 30), true, java.time.DayOfWeek.MONDAY, java.time.LocalTime.of(8, 0))));
        verifyNoInteractions(userRepository, mailSender);
    }

    @ParameterizedTest
    @CsvSource({"2026-08-18T06:30:00Z,true", "2026-12-15T07:30:00Z,true", "2026-08-18T06:29:00Z,false",
        "2026-08-18T06:31:00Z,false", "2026-08-17T06:30:00Z,false"})
    void scheduledDeliveryUsesThePersistedMadridDayAndMinute(String instant, boolean due) throws Exception {
        User owner = user();
        owner.setWeeklySummaryDeliveryDay(java.time.DayOfWeek.TUESDAY);
        owner.setWeeklySummaryDeliveryTime(java.time.LocalTime.of(8, 30));
        java.time.ZonedDateTime now = java.time.Instant.parse(instant).atZone(java.time.ZoneOffset.UTC);
        WeeklySummaryService service = service(properties(true));
        LocalDate friday = service.latestCompletedWeekEnd(owner, now.withZoneSameInstant(DateTimes.USER_ZONE).toLocalDate());
        SavedWeeklySummary saved = new SavedWeeklySummary();
        saved.setUser(owner);
        saved.setFridayDate(friday);
        var snapshot = new WeeklySummarySnapshot(1, friday.minusDays(6), friday, null,
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(), null, List.of(), List.of("Saved evidence"));
        saved.setSnapshotJson(new ObjectMapper().findAndRegisterModules().writeValueAsString(snapshot));
        when(userRepository.findByIdForUpdate(owner.getId())).thenReturn(Optional.of(owner));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(owner, friday)).thenReturn(Optional.of(saved));

        LocalDate reviewDate = friday.minusWeeks(2);
        if (due) when(workoutPlans.findDueReviewDate(owner, now.withZoneSameInstant(DateTimes.USER_ZONE).toLocalDate())).thenReturn(Optional.of(reviewDate));
        service.sendScheduled(owner, now);

        if (due) {
            verify(mailSender).send(owner, snapshot, null, reviewDate);
            assertEquals(now.toInstant(), saved.getScheduledEmailedAt());
        } else {
            verifyNoInteractions(savedSummaryRepository, mailSender);
            assertEquals(null, saved.getScheduledEmailedAt());
        }
        verifyNoInteractions(snapshotService);
    }

    @Test
    void scheduledDeliveryDoesNothingWhenDisabled() {
        WeeklySummaryService service = service(properties(false));
        User owner = user();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        when(userRepository.findByEmailAndAccessRoleAndAccessRevokedFalse("owner@example.com", AccessRole.OWNER)).thenReturn(Optional.of(owner));
        owner.setWeeklySummaryReminderDay(java.time.DayOfWeek.MONDAY);
        owner.setWeeklySummaryReminderTime(java.time.LocalTime.MIDNIGHT);
        when(userRepository.findByIdForUpdate(owner.getId())).thenReturn(Optional.of(owner));
        WeeklySummaryScheduler scheduler = new WeeklySummaryScheduler(userRepository, service, pushNotificationService, properties(false));

        scheduler.sendScheduledSummary();

        verify(userRepository).findByEmailAndAccessRoleAndAccessRevokedFalse("owner@example.com", AccessRole.OWNER);
        verifyNoInteractions(mailSender, notificationService, pushNotificationService);
    }

    @Test
    void scheduledReminderUsesItsOwnMadridScheduleWhenEmailIsDisabled() {
        User owner = user();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        owner.setWeeklySummaryReminderDay(java.time.DayOfWeek.TUESDAY);
        owner.setWeeklySummaryReminderTime(java.time.LocalTime.of(8, 30));
        java.time.ZonedDateTime now = java.time.ZonedDateTime.parse("2026-08-18T08:30:00+02:00[Europe/Madrid]");
        LocalDate friday = LocalDate.of(2026, 8, 14);
        when(userRepository.findByIdForUpdate(owner.getId())).thenReturn(Optional.of(owner));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(owner, friday)).thenReturn(Optional.empty());
        WeeklySummaryService service = service(properties(false));

        service.remindScheduled(owner, now);

        verify(notificationService).recordWeeklySummaryReminder(owner, friday, now.toOffsetDateTime());
        verifyNoInteractions(mailSender);
    }

    @Test
    void schedulerSendsDueReminderEvenWhenEmailIsDisabled() {
        User owner = user();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        InAppNotification reminder = new InAppNotification();
        reminder.setId(12L);
        reminder.setUser(owner);
        WeeklySummaryService weeklySummaryService = mock(WeeklySummaryService.class);
        when(userRepository.findByEmailAndAccessRoleAndAccessRevokedFalse("owner@example.com", AccessRole.OWNER)).thenReturn(Optional.of(owner));
        when(weeklySummaryService.remindScheduled(eq(owner), any(java.time.ZonedDateTime.class))).thenReturn(Optional.of(reminder));
        WeeklySummaryScheduler scheduler = new WeeklySummaryScheduler(userRepository, weeklySummaryService, pushNotificationService, properties(false));

        scheduler.sendScheduledSummary();

        verify(weeklySummaryService, org.mockito.Mockito.never()).sendScheduled(eq(owner), any(java.time.ZonedDateTime.class));
        verify(pushNotificationService).sendWeeklySummaryReminder(reminder);
    }

    @Test
    void scheduledEmailFailureDoesNotSkipTheIndependentReminder() {
        User owner = user();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        InAppNotification reminder = new InAppNotification();
        reminder.setId(13L);
        reminder.setUser(owner);
        WeeklySummaryService weeklySummaryService = mock(WeeklySummaryService.class);
        when(userRepository.findByEmailAndAccessRoleAndAccessRevokedFalse("owner@example.com", AccessRole.OWNER)).thenReturn(Optional.of(owner));
        doThrow(new IllegalStateException("mail unavailable")).when(weeklySummaryService).sendScheduled(eq(owner), any(java.time.ZonedDateTime.class));
        when(weeklySummaryService.remindScheduled(eq(owner), any(java.time.ZonedDateTime.class))).thenReturn(Optional.of(reminder));
        WeeklySummaryScheduler scheduler = new WeeklySummaryScheduler(userRepository, weeklySummaryService, pushNotificationService, properties(true));

        scheduler.sendScheduledSummary();

        verify(weeklySummaryService).remindScheduled(eq(owner), any(java.time.ZonedDateTime.class));
        verify(pushNotificationService).sendWeeklySummaryReminder(reminder);
    }

    @Test
    void scheduledReminderSkipsNotDueDisabledAndAlreadySavedWeeks() {
        User owner = user();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        owner.setWeeklySummaryReminderDay(java.time.DayOfWeek.TUESDAY);
        owner.setWeeklySummaryReminderTime(java.time.LocalTime.of(8, 30));
        java.time.ZonedDateTime due = java.time.ZonedDateTime.parse("2026-08-18T08:30:00+02:00[Europe/Madrid]");
        when(userRepository.findByIdForUpdate(owner.getId())).thenReturn(Optional.of(owner));
        when(savedSummaryRepository.findByUserAndFridayDateForUpdate(owner, LocalDate.of(2026, 8, 14)))
            .thenReturn(Optional.of(new SavedWeeklySummary()));
        WeeklySummaryService service = service(properties(true));

        service.remindScheduled(owner, due.minusMinutes(1));
        owner.setWeeklySummaryReminderEnabled(false);
        service.remindScheduled(owner, due);
        owner.setWeeklySummaryReminderEnabled(true);
        service.remindScheduled(owner, due);

        verify(notificationService).dismissWeeklySummaryRemindersForOtherWeeks(owner, LocalDate.of(2026, 8, 14), due.toOffsetDateTime());
        verify(notificationService).dismissWeeklySummaryReminder(owner, LocalDate.of(2026, 8, 14), due.toOffsetDateTime());
        verify(notificationService, never()).recordWeeklySummaryReminder(any(), any(), any());
    }

    @Test
    void schedulerDoesNotSendDuringOptInBackfillMode() {
        AppProperties enabledProperties = properties(true);
        WeeklySummaryService service = service(enabledProperties);
        WeeklySummaryScheduler scheduler = new WeeklySummaryScheduler(userRepository, service, pushNotificationService, enabledProperties);
        org.springframework.test.util.ReflectionTestUtils.setField(scheduler, "backfillMode", "dry-run");

        scheduler.sendScheduledSummary();

        verifyNoInteractions(userRepository, mailSender);
    }

    @Test
    void manualEmailSendRejectsOtherAccountsBeforeCheckingConfiguration() {
        User other = user();
        other.setEmail("other@example.com");
        WeeklySummaryService service = service(properties(false));

        var exception = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.send(other));

        assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(userRepository, savedSummaryRepository, mailSender);
    }

    private WeeklySummaryService service(AppProperties properties) {
        return new WeeklySummaryService(
            weightRepository,
            bloodPressureRepository,
            moodRepository,
            sleepRepository,
            sicknessRepository,
            backPainEpisodeRepository,
            calorieService,
            new WeeklyCaloriePlanService(mock(com.jllado.weightcontrol.repository.WeeklyCaloriePlanRepository.class), userRepository, mock(org.springframework.context.ApplicationEventPublisher.class)),
            workoutRepository,
            decisionOutcomeRepository,
            routineRepository,
            routineCheckinRepository,
            snapshotService,
            personalRecordService,
            new WeeklyMetricsCalculator(),
            mailSender,
            notificationService,
            userRepository,
            savedSummaryRepository,
            weeklyReflectionRepository,
            coachingPlanRepository,
            new ObjectMapper().findAndRegisterModules(),
            properties,
            mock(WeeklyNutritionSnapshotService.class),
            new WeeklyWorkoutTargetService(workoutPlans),
            workoutPlans
        );
    }

    private BackPainEpisode backPainEpisode(LocalDate date, BackPainSeverity severity, BackRegion region, BackSide side) {
        BackPainEpisode episode = new BackPainEpisode();
        episode.setEpisodeDate(date);
        episode.setSeverity(severity);
        episode.setRegion(region);
        episode.setSide(side);
        return episode;
    }

    private List<DailyStatus> statuses(LocalDate start) {
        return start.datesUntil(start.plusDays(7)).map(this::status).toList();
    }

    private WeeklyMetricsCalculator.Input emptyInput() {
        return new WeeklyMetricsCalculator.Input(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), targetDate -> 2000);
    }

    private Weight weight(LocalDate date, String value) {
        return weightAt(date, 8, value);
    }

    private Weight weightAt(LocalDate date, int hour, String value) {
        Weight weight = new Weight();
        weight.setMeasuredAt(DateTimes.startOfDay(date).plusHours(hour));
        weight.setWeight(new BigDecimal(value));
        return weight;
    }

    private BloodPressure bloodPressure(LocalDate date, int upper, int lower) {
        return bloodPressureAt(date, 9, upper, lower);
    }

    private BloodPressure bloodPressureAt(LocalDate date, int hour, int upper, int lower) {
        BloodPressure bloodPressure = new BloodPressure();
        bloodPressure.setMeasuredAt(DateTimes.startOfDay(date).plusHours(hour));
        bloodPressure.setUpper(upper);
        bloodPressure.setLower(lower);
        return bloodPressure;
    }

    private Routine routine(User user, LocalDate startDate, String name) {
        Routine routine = new Routine();
        routine.setUser(user);
        routine.setStartDate(DateTimes.startOfDay(startDate));
        routine.setName(name);
        return routine;
    }

    private RoutineCheckin checkin(Routine routine, LocalDate date, int hour) {
        RoutineCheckin checkin = new RoutineCheckin();
        checkin.setRoutine(routine);
        checkin.setCheckedAt(DateTimes.startOfDay(date).plusHours(hour));
        return checkin;
    }

    private DailyStatus status(LocalDate date) {
        DailyStatus status = new DailyStatus();
        status.setStatusDate(date);
        status.setRoutinesDone(1);
        status.setTotalRoutines(2);
        status.setTotalWeightRoutines(0);
        status.setTotalBloodPressureRoutines(0);
        status.setTotalFlexibilityRoutines(0);
        status.setTotalMindRoutines(0);
        status.setRoutinesPercentage(new BigDecimal("50.00"));
        status.setWeightPercentage(BigDecimal.ZERO);
        status.setBloodPressurePercentage(BigDecimal.ZERO);
        status.setFlexibilityPercentage(BigDecimal.ZERO);
        status.setMindPercentage(BigDecimal.ZERO);
        return status;
    }

    private User user() {
        User user = new User();
        user.setId(1L);
        user.setEmail("owner@example.com");
        user.setTypicalCaloriesSaturday(2000);
        user.setTypicalCaloriesSunday(2000);
        user.setTypicalCaloriesMonday(2000);
        user.setTypicalCaloriesTuesday(2000);
        user.setTypicalCaloriesWednesday(2000);
        user.setTypicalCaloriesThursday(2000);
        user.setTypicalCaloriesFriday(2000);
        return user;
    }

    private AppProperties properties(boolean enabled) {
        return new AppProperties(
            new AppProperties.Auth("client", "test-jwt-secret-test-jwt-secret", 7, false),
            new AppProperties.Cors(List.of()),
            new AppProperties.Storage(Path.of("data")),
            new AppProperties.ChatGptActions("", "owner@example.com", "https://test.example", "test-file-signing-secret-32-bytes-long"),
            new AppProperties.Push(false, "", "", "", ""),
            new AppProperties.WeeklySummary(enabled, "owner@example.com", "owner@example.com", "sender@example.com", "https://weight.example")
        );
    }
}
