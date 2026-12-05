package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.util.DeliveryLanguage;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.HistoryEventResponse;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionResponse;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryArchiveResponse;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryDetailResponse;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryListItem;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryPreviewResponse;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryConfigResponse;
import com.jllado.weightcontrol.api.dto.WeeklySummaryDtos.WeeklySummaryScheduleRequest;
import com.jllado.weightcontrol.config.AppProperties;
import com.jllado.weightcontrol.domain.BackPainEpisode;
import com.jllado.weightcontrol.domain.BackPainSeverity;
import com.jllado.weightcontrol.domain.BackRegion;
import com.jllado.weightcontrol.domain.BackSide;
import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.domain.CoachingPlan;
import com.jllado.weightcontrol.domain.DailyStatus;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.RoutineCadence;
import com.jllado.weightcontrol.domain.RoutineCheckin;
import com.jllado.weightcontrol.domain.SavedWeeklySummary;
import com.jllado.weightcontrol.domain.InAppNotification;
import com.jllado.weightcontrol.domain.Sickness;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WeeklyReflection;
import com.jllado.weightcontrol.domain.Weight;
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
import com.jllado.weightcontrol.repository.WorkoutPlanRepository;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.BloodPressureMeasurement;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.BackPainSummary;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.BackPainPeriodSummary;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.GoalEvidence;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.OutcomeMeasurements;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.PriorWeightMeasurement;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.PersonalRecordSnapshot;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.RoutineProgress;
import com.jllado.weightcontrol.service.WeeklySummarySnapshot.WeightMeasurement;
import com.jllado.weightcontrol.util.DateTimes;
import com.jllado.weightcontrol.util.Numbers;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Service
public class WeeklySummaryService {

    static final int SNAPSHOT_SCHEMA_VERSION = 14;
    private static final Logger LOG = LoggerFactory.getLogger(WeeklySummaryService.class);

    private final WeightRepository weightRepository;
    private final BloodPressureRepository bloodPressureRepository;
    private final MoodRepository moodRepository;
    private final SleepRepository sleepRepository;
    private final SicknessRepository sicknessRepository;
    private final BackPainEpisodeRepository backPainEpisodeRepository;
    private final CalorieService calorieService;
    private final WeeklyCaloriePlanService caloriePlans;
    private final WorkoutRepository workoutRepository;
    private final DecisionOutcomeRepository decisionOutcomeRepository;
    private final RoutineRepository routineRepository;
    private final RoutineCheckinRepository routineCheckinRepository;
    private final DailyStatusSnapshotService snapshotService;
    private final PersonalRecordService personalRecordService;
    private final WeeklyMetricsCalculator metricsCalculator;
    private final WeeklySummaryMailSender mailSender;
    private final InAppNotificationService notificationService;
    private final UserRepository userRepository;
    private final SavedWeeklySummaryRepository savedSummaryRepository;
    private final WeeklyReflectionRepository weeklyReflectionRepository;
    private final CoachingPlanRepository coachingPlanRepository;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final WeeklyNutritionSnapshotService nutritionSnapshots;
    private final WeeklyWorkoutTargetService workoutTargets;
    private final WorkoutPlanRepository workoutPlans;

    public WeeklySummaryService(
        WeightRepository weightRepository,
        BloodPressureRepository bloodPressureRepository,
        MoodRepository moodRepository,
        SleepRepository sleepRepository,
        SicknessRepository sicknessRepository,
        BackPainEpisodeRepository backPainEpisodeRepository,
        CalorieService calorieService,
        WeeklyCaloriePlanService caloriePlans,
        WorkoutRepository workoutRepository,
        DecisionOutcomeRepository decisionOutcomeRepository,
        RoutineRepository routineRepository,
        RoutineCheckinRepository routineCheckinRepository,
        DailyStatusSnapshotService snapshotService,
        PersonalRecordService personalRecordService,
        WeeklyMetricsCalculator metricsCalculator,
        WeeklySummaryMailSender mailSender,
        InAppNotificationService notificationService,
        UserRepository userRepository,
        SavedWeeklySummaryRepository savedSummaryRepository,
        WeeklyReflectionRepository weeklyReflectionRepository,
        CoachingPlanRepository coachingPlanRepository,
        ObjectMapper objectMapper,
        AppProperties properties,
        WeeklyNutritionSnapshotService nutritionSnapshots,
        WeeklyWorkoutTargetService workoutTargets,
        WorkoutPlanRepository workoutPlans
    ) {
        this.weightRepository = weightRepository;
        this.bloodPressureRepository = bloodPressureRepository;
        this.moodRepository = moodRepository;
        this.sleepRepository = sleepRepository;
        this.sicknessRepository = sicknessRepository;
        this.backPainEpisodeRepository = backPainEpisodeRepository;
        this.calorieService = calorieService;
        this.caloriePlans = caloriePlans;
        this.workoutRepository = workoutRepository;
        this.decisionOutcomeRepository = decisionOutcomeRepository;
        this.routineRepository = routineRepository;
        this.routineCheckinRepository = routineCheckinRepository;
        this.snapshotService = snapshotService;
        this.personalRecordService = personalRecordService;
        this.metricsCalculator = metricsCalculator;
        this.mailSender = mailSender;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.savedSummaryRepository = savedSummaryRepository;
        this.weeklyReflectionRepository = weeklyReflectionRepository;
        this.coachingPlanRepository = coachingPlanRepository;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.nutritionSnapshots = nutritionSnapshots;
        this.workoutTargets = workoutTargets;
        this.workoutPlans = workoutPlans;
    }

    @Transactional
    public void send(User user) {
        requireOwner(user);
        requireEnabled();
        LocalDate deliveryDate = LocalDate.now(DateTimes.USER_ZONE);
        LocalDate fridayDate = latestCompletedWeekEnd(user, deliveryDate);
        SavedWeeklySummary saved = createForFriday(user, fridayDate);
        sendSavedSummary(user, saved, deliveryDate);
        LOG.info("Sent weekly summary for {}", fridayDate);
    }

    public WeeklySummaryConfigResponse config(User user) {
        boolean canSend = user.getEmail().equalsIgnoreCase(properties.weeklySummary().ownerEmail());
        return new WeeklySummaryConfigResponse(properties.weeklySummary().enabled(), canSend,
            canSend ? properties.weeklySummary().recipientEmail() : null, user.getWeeklySummaryDeliveryDay(),
            user.getWeeklySummaryDeliveryTime(), user.isWeeklySummaryReminderEnabled(),
            user.getWeeklySummaryReminderDay(), user.getWeeklySummaryReminderTime(), DateTimes.USER_ZONE.getId());
    }

    @Transactional
    public WeeklySummaryConfigResponse updateDeliverySchedule(User user, WeeklySummaryScheduleRequest request) {
        requireOwner(user);
        User owner = userRepository.findByIdForUpdate(user.getId()).orElseThrow(() -> new IllegalArgumentException("User not found"));
        owner.setWeeklySummaryDeliveryDay(request.deliveryDay());
        owner.setWeeklySummaryDeliveryTime(request.deliveryTime().truncatedTo(ChronoUnit.MINUTES));
        owner.setWeeklySummaryReminderEnabled(request.reminderEnabled());
        owner.setWeeklySummaryReminderDay(request.reminderDay());
        owner.setWeeklySummaryReminderTime(request.reminderTime().truncatedTo(ChronoUnit.MINUTES));
        if (!request.reminderEnabled()) {
            notificationService.dismissWeeklySummaryReminders(owner, OffsetDateTime.now(DateTimes.USER_ZONE));
        }
        return config(userRepository.save(owner));
    }

    @Transactional
    public void sendScheduled(User user, ZonedDateTime now) {
        requireOwner(user);
        requireEnabled();
        User owner = userRepository.findByIdForUpdate(user.getId()).orElseThrow(() -> new IllegalArgumentException("User not found"));
        ZonedDateTime localNow = now.withZoneSameInstant(DateTimes.USER_ZONE);
        if (owner.getWeeklySummaryDeliveryDay() != localNow.getDayOfWeek()
            || !owner.getWeeklySummaryDeliveryTime().equals(localNow.toLocalTime().truncatedTo(ChronoUnit.MINUTES))) return;
        LocalDate friday = latestCompletedWeekEnd(owner, localNow.toLocalDate());
        SavedWeeklySummary saved = createForLockedUserIfMissing(owner, friday).summary();
        if (saved.getScheduledEmailedAt() != null) return;
        sendSavedSummary(owner, saved, localNow.toLocalDate());
        saved.setScheduledEmailedAt(now.toInstant());
        savedSummaryRepository.save(saved);
        LOG.info("Sent scheduled weekly summary for {}", friday);
    }

    @Transactional
    public Optional<InAppNotification> remindScheduled(User user, ZonedDateTime now) {
        requireOwner(user);
        User owner = userRepository.findByIdForUpdate(user.getId()).orElseThrow(() -> new IllegalArgumentException("User not found"));
        ZonedDateTime localNow = now.withZoneSameInstant(DateTimes.USER_ZONE);
        if (!owner.isWeeklySummaryReminderEnabled()
            || owner.getWeeklySummaryReminderDay() != localNow.getDayOfWeek()
            || !owner.getWeeklySummaryReminderTime().equals(localNow.toLocalTime().truncatedTo(ChronoUnit.MINUTES))) {
            return Optional.empty();
        }
        LocalDate friday = latestCompletedWeekEnd(owner, localNow.toLocalDate());
        OffsetDateTime evaluatedAt = now.toOffsetDateTime();
        notificationService.dismissWeeklySummaryRemindersForOtherWeeks(owner, friday, evaluatedAt);
        if (savedSummaryRepository.findByUserAndFridayDateForUpdate(owner, friday).isPresent()) {
            notificationService.dismissWeeklySummaryReminder(owner, friday, evaluatedAt);
            return Optional.empty();
        }
        return notificationService.recordWeeklySummaryReminder(owner, friday, evaluatedAt);
    }

    private void sendSavedSummary(User user, SavedWeeklySummary saved, LocalDate deliveryDate) {
        mailSender.send(user, readSnapshot(saved), weeklyReflectionRepository.findByWeeklySummary(saved).orElse(null),
            workoutPlans.findDueReviewDate(user, deliveryDate).orElse(null));
    }

    @Transactional
    public WeeklySummaryArchiveResponse archive(User user, int page, int size, LocalDate selectedFridayDate) {
        if (page < 0 || size < 1 || size > 100) throw new BadRequestException("Archive page must be non-negative and size must be between 1 and 100");
        if (selectedFridayDate != null && savedSummaryRepository.existsByUserAndFridayDate(user, selectedFridayDate)) {
            page = (int) (savedSummaryRepository.countByUserAndFridayDateAfter(user, selectedFridayDate) / size);
        }
        Page<SavedWeeklySummary> summariesPage = savedSummaryRepository.findByUserOrderByFridayDateDescIdDesc(
            user,
            PageRequest.of(page, size, Sort.by(Sort.Order.desc("fridayDate"), Sort.Order.desc("id")))
        );
        List<SavedWeeklySummary> summaries = summariesPage.getContent();
        Set<Long> summaryIdsWithReflections = summaries.isEmpty() ? Set.of() : weeklyReflectionRepository.findByWeeklySummaryIn(summaries).stream()
            .map(reflection -> reflection.getWeeklySummary().getId())
            .collect(java.util.stream.Collectors.toSet());
        return new WeeklySummaryArchiveResponse(
            latestCompletedWeekEnd(user, LocalDate.now(DateTimes.USER_ZONE)),
            !properties.chatGptActions().token().isBlank(),
            summaries.stream().map(summary -> new WeeklySummaryListItem(
                readSnapshot(summary, ArchivePeriod.class).periodStart(),
                summary.getFridayDate(),
                summary.getCreatedAt(),
                summaryIdsWithReflections.contains(summary.getId())
            )).toList(),
            summariesPage.getNumber(),
            summariesPage.getSize(),
            summariesPage.getTotalElements(),
            summariesPage.getTotalPages()
        );
    }

    @Transactional
    public WeeklySummaryPreviewResponse preview(User user, LocalDate today) {
        return previewForFriday(user, latestCompletedWeekEnd(user, today), today);
    }

    @Transactional
    public WeeklySummaryPreviewResponse previewForFriday(User user, LocalDate fridayDate, LocalDate today) {
        requireCompletedPeriod(user, fridayDate, today);
        Optional<SavedWeeklySummary> saved = savedSummaryRepository.findByUserAndFridayDate(user, fridayDate);
        WeeklySummarySnapshot snapshot = saved.map(this::readSnapshot).orElseGet(() -> buildSnapshot(user, fridayDate));
        boolean canCreate = saved.isEmpty();
        return new WeeklySummaryPreviewResponse(
            snapshot.periodStart(),
            fridayDate,
            canCreate,
            saved.isPresent(),
            snapshot
        );
    }

    @Transactional
    public WeeklySummaryDetailResponse createLatest(User user, LocalDate today) {
        LocalDate fridayDate = latestCompletedWeekEnd(user, today);
        return createForFridayDetail(user, fridayDate, today);
    }

    @Transactional
    public WeeklySummaryDetailResponse createForFridayDetail(User user, LocalDate fridayDate, LocalDate today) {
        return detail(user, createForFriday(user, fridayDate, today));
    }

    @Transactional
    public Optional<WeeklySummaryDetailResponse> detail(User user, LocalDate fridayDate) {
        return savedSummaryRepository.findByUserAndFridayDate(user, fridayDate).map(saved -> detail(user, saved));
    }

    @Transactional
    public SavedWeeklySummary createForFriday(User user, LocalDate fridayDate) {
        return createForFriday(user, fridayDate, LocalDate.now(DateTimes.USER_ZONE));
    }

    @Transactional
    public SavedWeeklySummary createForFriday(User user, LocalDate fridayDate, LocalDate today) {
        return createForFridayIfMissing(user, fridayDate, today).summary();
    }

    @Transactional
    public CreationResult createForFridayIfMissing(User user, LocalDate fridayDate, LocalDate today) {
        requireCompletedPeriod(user, fridayDate, today);
        User lockedUser = userRepository.findByIdForUpdate(user.getId())
            .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return createForLockedUserIfMissing(lockedUser, fridayDate);
    }

    private CreationResult createForLockedUserIfMissing(User lockedUser, LocalDate fridayDate) {
        Optional<SavedWeeklySummary> existing = savedSummaryRepository.findByUserAndFridayDateForUpdate(lockedUser, fridayDate);
        if (existing.isPresent()) {
            notificationService.dismissWeeklySummaryReminder(lockedUser, fridayDate, OffsetDateTime.now(DateTimes.USER_ZONE));
            return new CreationResult(existing.get(), false);
        }
        SavedWeeklySummary saved = new SavedWeeklySummary();
        saved.setUser(lockedUser);
        saved.setFridayDate(fridayDate);
        saved.setSnapshotJson(writeSnapshot(buildSnapshot(lockedUser, fridayDate)));
        saved.setCreatedAt(Instant.now());
        SavedWeeklySummary created = savedSummaryRepository.save(saved);
        notificationService.dismissWeeklySummaryReminder(lockedUser, fridayDate, OffsetDateTime.now(DateTimes.USER_ZONE));
        return new CreationResult(created, true);
    }

    public record CreationResult(SavedWeeklySummary summary, boolean created) {
    }

    private void requireCompletedPeriod(User user, LocalDate end, LocalDate today) {
        if (!today.isAfter(end)) throw new BadRequestException("Weekly summaries can only be saved after the period has ended");
        if (!PlanningWeekService.period(user, end).end().equals(end))
            throw new BadRequestException("The date must be the end of a planning week");
    }

    public List<String> outcomeWarnings(User user, LocalDate periodEnd) {
        return outcomeWarnings(outcomeMeasurements(user, periodEnd), periodEnd);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ArchivePeriod(LocalDate periodStart) { }

    @Transactional
    public WeeklySummarySnapshot readSnapshot(SavedWeeklySummary saved) {
        return readSnapshot(saved, WeeklySummarySnapshot.class);
    }

    private <T> T readSnapshot(SavedWeeklySummary saved, Class<T> type) {
        try {
            return objectMapper.readValue(saved.getSnapshotJson(), type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Saved weekly summary snapshot is invalid", exception);
        }
    }

    public Optional<LocalDate> earliestUnderlyingDate(User user) {
        return Stream.of(
                weightRepository.findFirstByUserOrderByMeasuredAtAsc(user).map(weight -> DateTimes.toLocalDate(weight.getMeasuredAt())),
                bloodPressureRepository.findFirstByUserOrderByMeasuredAtAsc(user).map(value -> DateTimes.toLocalDate(value.getMeasuredAt())),
                moodRepository.findFirstByUserOrderByMoodDateAsc(user).map(value -> value.getMoodDate()),
                sleepRepository.findFirstByUserOrderBySleepDateAsc(user).map(value -> value.getSleepDate()),
                calorieService.findFirstRecordedDate(user),
                workoutRepository.findFirstByUserOrderByWorkoutDateAsc(user).map(value -> value.getWorkoutDate()),
                sicknessRepository.findFirstByUserOrderBySicknessDateAsc(user).map(Sickness::getSicknessDate),
                decisionOutcomeRepository.findFirstByUserOrderByOutcomeDateAscIdAsc(user).map(value -> value.getOutcomeDate()),
                routineCheckinRepository.findFirstByRoutineUserOrderByCheckedAtAsc(user).map(value -> DateTimes.toLocalDate(value.getCheckedAt())),
                routineRepository.findFirstByUserOrderByStartDateAsc(user).map(value -> DateTimes.toLocalDate(value.getStartDate()))
            )
            .flatMap(Optional::stream)
            .min(Comparator.naturalOrder());
    }

    WeeklySummaryMeasurements latestMeasurements(User user, WeeklyMetrics.Progress progress) {
        return new WeeklySummaryMeasurements(
            latestMeasurements(user),
            latestMeasurementsAtPeriodEnd(user, progress.previousComparablePeriod().endDate()),
            latestMeasurementsAtPeriodEnd(user, progress.yearAgoComparablePeriod().endDate())
        );
    }

    private WeeklySummaryMeasurements.PeriodMeasurements latestMeasurements(User user) {
        return new WeeklySummaryMeasurements.PeriodMeasurements(
            weightRepository.findFirstByUserOrderByMeasuredAtDesc(user).orElse(null),
            bloodPressureRepository.findFirstByUserOrderByMeasuredAtDesc(user).orElse(null)
        );
    }

    private WeeklySummaryMeasurements.PeriodMeasurements latestMeasurementsAtPeriodEnd(User user, LocalDate periodEnd) {
        OffsetDateTime endExclusive = DateTimes.startOfDay(periodEnd.plusDays(1));
        return new WeeklySummaryMeasurements.PeriodMeasurements(
            weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, endExclusive).orElse(null),
            bloodPressureRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, endExclusive).orElse(null)
        );
    }

    private WeeklyMetrics.Progress buildProgress(User user, WeeklyMetricsCalculator.ComparisonPeriods periods, Map<LocalDate, Integer> calorieTargets, List<Workout> workouts) {
        LocalDate periodEnd = periods.current().end();
        LocalDate dataStart = periods.yearAgo().start();
        OffsetDateTime dataStartTime = DateTimes.startOfDay(dataStart);
        OffsetDateTime dataEndExclusive = DateTimes.startOfDay(periodEnd.plusDays(1));
        List<DailyStatus> statuses = Stream.of(periods.yearAgo(), periods.previous(), periods.current())
            .flatMap(window -> window.start().datesUntil(window.end().plusDays(1)))
            .map(date -> snapshotService.getReadOnly(user, date))
            .toList();
        List<Routine> routines = routineRepository.findByUserOrderByStartDateAsc(user).stream()
            .filter(routine -> !DateTimes.toLocalDate(routine.getStartDate()).isAfter(periodEnd))
            .toList();
        List<RoutineCheckin> routineCheckins = routines.stream()
            .filter(routine -> routine.getCadence() == RoutineCadence.DAILY)
            .flatMap(routine -> routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(routine, dataStartTime, dataEndExclusive).stream())
            .toList();
        WeeklyMetricsCalculator.Input input = new WeeklyMetricsCalculator.Input(
            statuses,
            weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, dataStartTime, dataEndExclusive),
            bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, dataStartTime, dataEndExclusive),
            moodRepository.findByUserAndMoodDateBetweenOrderByMoodDateAsc(user, dataStart, periodEnd),
            sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(user, dataStart, periodEnd),
            calorieService.findBetween(user, dataStart, periodEnd),
            workouts,
            sicknessRepository.findByUserAndSicknessDateBetweenOrderBySicknessDateAsc(user, dataStart, periodEnd),
            decisionOutcomeRepository.findByUserAndOutcomeDateBetweenOrderByOutcomeDateAscIdAsc(user, dataStart, periodEnd),
            routineCheckins,
            calorieTargets::get
        );
        return metricsCalculator.progress(user, periodEnd, input);
    }

    private WeeklySummarySnapshot buildSnapshot(User user, LocalDate fridayDate) {
        var periods = WeeklyMetricsCalculator.comparisonPeriods(user, fridayDate);
        var calorieTargets = WeeklyCaloriePlanService.caloriesByDate(caloriePlans.effectiveTargets(user, periods.yearAgo().start(), fridayDate));
        var workouts = workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, periods.yearAgo().start(), fridayDate);
        WeeklyMetrics.Progress progress = buildProgress(user, periods, calorieTargets, workouts);
        LocalDate periodStart = progress.currentPeriod().startDate();
        OutcomeMeasurements outcomes = outcomeMeasurements(user, fridayDate);
        return new WeeklySummarySnapshot(
            SNAPSHOT_SCHEMA_VERSION,
            periodStart,
            fridayDate,
            progress,
            outcomes,
            backPainSummaryForSnapshot(user, progress),
            routineProgress(user, periodStart, fridayDate),
            goalEvidence(user, fridayDate),
            personalRecordService.improvedHistoryBetween(user, periodStart, fridayDate).stream()
                .map(WeeklySummaryService::personalRecordSnapshot)
                .toList(),
            outcomeWarnings(outcomes, fridayDate),
            nutritionSnapshots.capture(user, periods, calorieTargets),
            weeklyRoutineProgress(user, periodStart, fridayDate),
            captureEmailGoals(user),
            workoutTargets.capture(user, fridayDate, workouts),
            weeklyWeightHistory(user, progress)
        );
    }

    private WeeklySummarySnapshot.WeeklyWeightHistory weeklyWeightHistory(User user, WeeklyMetrics.Progress progress) {
        var current = progress.currentPeriod();
        if (current.weight() == null || progress.previousComparablePeriod().weight() != null) return null;
        return new WeeklySummarySnapshot.WeeklyWeightHistory(priorWeightBefore(user, DateTimes.startOfDay(current.startDate())));
    }

    static WeeklySummarySnapshot.EmailGoals captureEmailGoals(User user) {
        return new WeeklySummarySnapshot.EmailGoals(Instant.now(), BigDecimal.valueOf(user.getWeeklyAverageCalorieMaximum()), user.getInShapeBodyFatLimit(),
            new WeeklySummarySnapshot.FixedRules(2, 21600, "Average of recorded nights", BigDecimal.valueOf(4), BigDecimal.valueOf(3), List.of(
                new WeeklySummarySnapshot.BloodPressureRule("CRISIS", 180, 120, "#c53030"),
                new WeeklySummarySnapshot.BloodPressureRule("HYPER", 140, 90, "#c05621"),
                new WeeklySummarySnapshot.BloodPressureRule("HIGH", 130, 80, "#975a16"),
                new WeeklySummarySnapshot.BloodPressureRule("ELEVATED", 120, null, "#317db6"),
                new WeeklySummarySnapshot.BloodPressureRule("NORMAL", null, null, "#2f855a")
            ), List.of(
                classification("OBESITY", 35, "#c53030"), classification("OVERWEIGHT", 30, "#c05621"),
                classification("BAD_SHAPE", 25, "#975a16"), classification("NORMAL", 22, "#6b8e23"),
                classification("GOOD", 17, "#6b8e23"), classification("EXCELLENT", 13, "#2f855a"),
                classification("COMPETITION", 9, "#6b8e23"), classification("LOW_FAT", 5, "#c53030")
            ), List.of(
                classification("EXCELLENT", 4, "#2f855a"), classification("GOOD", 3, "#6b8e23"),
                classification("FAIR", 2, "#975a16"), classification("POOR", 1, "#c05621"),
                classification("BAD", 0, "#c53030")
            ), 1));
    }

    private static WeeklySummarySnapshot.ClassificationRule classification(String label, int threshold, String color) {
        return new WeeklySummarySnapshot.ClassificationRule(label, BigDecimal.valueOf(threshold), color);
    }

    BackPainSummary backPainSummary(User user, LocalDate periodStart, LocalDate periodEnd) {
        List<BackPainEpisode> checkIns = backPainEpisodeRepository.findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, periodStart, periodEnd);
        List<BackPainEpisode> episodes = checkIns.stream().filter(entry -> entry.getSeverity() != BackPainSeverity.NONE).toList();
        Map<BackPainSeverity, Integer> severityCounts = countsBy(episodes, BackPainEpisode::getSeverity, BackPainSeverity.class);
        Map<BackRegion, Integer> regionCounts = countsBy(episodes.stream().filter(entry -> entry.getRegion() != null).toList(), BackPainEpisode::getRegion, BackRegion.class);
        Map<BackSide, Integer> sideCounts = countsBy(episodes.stream().filter(entry -> entry.getSide() != null).toList(), BackPainEpisode::getSide, BackSide.class);
        int painDayCount = (int) episodes.stream().map(BackPainEpisode::getEpisodeDate).distinct().count();
        return new BackPainSummary(checkIns.size(), episodes.size(), painDayCount, severityCounts, regionCounts, sideCounts);
    }

    private BackPainSummary backPainSummaryForSnapshot(User user, WeeklyMetrics.Progress progress) {
        var currentPeriod = progress.currentPeriod();
        var previous = progress.previousComparablePeriod();
        var year = progress.yearAgoComparablePeriod();
        BackPainSummary current = backPainSummary(user, currentPeriod.startDate(), currentPeriod.endDate());
        BackPainPeriodSummary lastWeek = backPainComparison(user, previous.startDate(), previous.endDate());
        BackPainPeriodSummary yearAgo = backPainComparison(user, year.startDate(), year.endDate());
        return new BackPainSummary(
            current.checkInCount(), current.episodeCount(), current.painDayCount(),
            current.episodesBySeverity(), current.episodesByRegion(), current.episodesBySide(),
            lastWeek, yearAgo
        );
    }

    private BackPainPeriodSummary backPainComparison(User user, LocalDate periodStart, LocalDate periodEnd) {
        BackPainSummary summary = backPainSummary(user, periodStart, periodEnd);
        return new BackPainPeriodSummary(summary.checkInCount(), summary.episodeCount());
    }

    private static <K extends Enum<K>> Map<K, Integer> countsBy(List<BackPainEpisode> episodes, Function<BackPainEpisode, K> key, Class<K> keyType) {
        Map<K, Integer> counts = new EnumMap<>(keyType);
        episodes.forEach(episode -> counts.merge(key.apply(episode), 1, Integer::sum));
        return Map.copyOf(counts);
    }

    private List<String> outcomeWarnings(OutcomeMeasurements outcomes, LocalDate end) {
        String range = " from " + end + " through " + end.plusDays(2) + ".";
        List<String> warnings = new java.util.ArrayList<>();
        if (outcomes.weight() == null) warnings.add("No weight measurement was recorded" + range);
        if (outcomes.bloodPressure() == null) warnings.add("No blood pressure measurement was recorded" + range);
        return List.copyOf(warnings);
    }

    OutcomeMeasurements outcomeMeasurements(User user, LocalDate fridayDate) {
        OffsetDateTime start = DateTimes.startOfDay(fridayDate);
        OffsetDateTime end = DateTimes.startOfDay(fridayDate.plusDays(3));
        List<Weight> weights = weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, start, end);
        List<BloodPressure> bloodPressures = bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, start, end);
        WeightMeasurement weight = selectWeight(weights, fridayDate);
        BloodPressureMeasurement bloodPressure = selectBloodPressure(bloodPressures, fridayDate);
        PriorWeightMeasurement priorWeight = weight == null ? priorWeightBefore(user, start) : null;
        BloodPressureMeasurement priorBloodPressure = bloodPressure == null
            ? bloodPressureRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, start)
                .map(WeeklySummaryService::toBloodPressureMeasurement).orElse(null)
            : null;
        return new OutcomeMeasurements(weight, bloodPressure, priorWeight, priorBloodPressure);
    }

    private PriorWeightMeasurement priorWeightBefore(User user, OffsetDateTime cutoff) {
        return weightRepository.findFirstByUserAndMeasuredAtLessThanOrderByMeasuredAtDesc(user, cutoff)
            .map(value -> new PriorWeightMeasurement(DateTimes.toLocalDate(value.getMeasuredAt()), value.getWeight())).orElse(null);
    }

    private WeightMeasurement selectWeight(List<Weight> weights, LocalDate fridayDate) {
        return Stream.of(fridayDate, fridayDate.plusDays(1), fridayDate.plusDays(2))
            .map(date -> weights.stream().filter(weight -> DateTimes.toLocalDate(weight.getMeasuredAt()).equals(date)).max(Comparator.comparing(Weight::getMeasuredAt)))
            .flatMap(Optional::stream)
            .findFirst()
            .map(weight -> new WeightMeasurement(
                DateTimes.toLocalDate(weight.getMeasuredAt()),
                weight.getWeight(),
                weight.getFatPercentage(),
                weight.getFat(),
                weight.getMusclePercentage(),
                weight.getMuscle()
            ))
            .orElse(null);
    }

    private BloodPressureMeasurement selectBloodPressure(List<BloodPressure> readings, LocalDate fridayDate) {
        return Stream.of(fridayDate, fridayDate.plusDays(1), fridayDate.plusDays(2))
            .map(date -> readings.stream().filter(value -> DateTimes.toLocalDate(value.getMeasuredAt()).equals(date)).max(Comparator.comparing(BloodPressure::getMeasuredAt)))
            .flatMap(Optional::stream)
            .findFirst()
            .map(WeeklySummaryService::toBloodPressureMeasurement)
            .orElse(null);
    }

    private static BloodPressureMeasurement toBloodPressureMeasurement(BloodPressure value) {
        return new BloodPressureMeasurement(DateTimes.toLocalDate(value.getMeasuredAt()), value.getUpper(), value.getLower());
    }

    List<WeeklySummarySnapshot.WeeklyRoutineProgress> weeklyRoutineProgress(User user, LocalDate periodStart, LocalDate periodEnd) {
        return routineRepository.findByUserOrderByStartDateAsc(user).stream()
            .filter(routine -> routine.getCadence() == RoutineCadence.WEEKLY && !DateTimes.toLocalDate(routine.getStartDate()).isAfter(periodEnd))
            .map(routine -> {
                var checkinDates = routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(
                    routine, DateTimes.startOfDay(periodStart), DateTimes.startOfDay(periodEnd.plusDays(1))).stream()
                    .map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt())).distinct().sorted().toList();
                int completed = checkinDates.isEmpty() ? 0 : 1;
                return new WeeklySummarySnapshot.WeeklyRoutineProgress(routine.getName(), completed, 1, Numbers.percentage(completed, 1), checkinDates);
            }).toList();
    }

    List<RoutineProgress> routineProgress(User user, LocalDate periodStart, LocalDate periodEnd) {
        return routineRepository.findByUserOrderByStartDateAsc(user).stream()
            .filter(routine -> routine.getCadence() == RoutineCadence.DAILY)
            .map(routine -> {
                LocalDate routineStart = DateTimes.toLocalDate(routine.getStartDate());
                LocalDate eligibleStart = routineStart.isAfter(periodStart) ? routineStart : periodStart;
                int eligibleDays = eligibleStart.isAfter(periodEnd) ? 0 : (int) (periodEnd.toEpochDay() - eligibleStart.toEpochDay() + 1);
                if (eligibleDays == 0) {
                    return null;
                }
                Set<LocalDate> completedDates = routineCheckinRepository.findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(
                        routine,
                        DateTimes.startOfDay(eligibleStart),
                        DateTimes.startOfDay(periodEnd.plusDays(1))
                    ).stream()
                    .map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt()))
                    .collect(java.util.stream.Collectors.toSet());
                return new RoutineProgress(
                    routine.getName(),
                    completedDates.size(),
                    eligibleDays,
                    Numbers.percentage(completedDates.size(), eligibleDays)
                );
            })
            .filter(java.util.Objects::nonNull)
            .toList();
    }

    private GoalEvidence goalEvidence(User user, LocalDate fridayDate) {
        Optional<CoachingPlan> plan = coachingPlanRepository.findByUser(user);
        if (plan.isEmpty()) {
            return new GoalEvidence(false, null, null, null, "No coaching plan is saved.");
        }
        CoachingPlan current = plan.get();
        LocalDate updatedDate = current.getUpdatedAt().atZone(DateTimes.USER_ZONE).toLocalDate();
        if (current.getStartDate().isAfter(fridayDate) || updatedDate.isAfter(fridayDate)) {
            return new GoalEvidence(false, null, null, null, "The coaching plan version applicable to this week is not available.");
        }
        return new GoalEvidence(true, current.getGoal(), current.getStartDate(), current.getReviewDate(), null);
    }

    private static PersonalRecordSnapshot personalRecordSnapshot(HistoryEventResponse record) {
        String subjectLabel = record.subject().type().equals(record.domain().name()) ? null : record.subject().label();
        return new PersonalRecordSnapshot(record.metricLabel(), subjectLabel, record.value(), record.unit(), record.recordDate());
    }

    private WeeklySummaryDetailResponse detail(User user, SavedWeeklySummary saved) {
        WeeklyReflection reflection = weeklyReflectionRepository.findByWeeklySummary(saved).orElse(null);
        WeeklySummarySnapshot snapshot = readSnapshot(saved);
        WeeklyReflectionResponse response = reflection == null ? null : WeeklyReflectionResponse.from(reflection);
        return new WeeklySummaryDetailResponse(
            snapshot.periodStart(),
            saved.getFridayDate(),
            saved.getCreatedAt(),
            snapshot,
            response,
            WeeklySummaryPresentationMapper.create(snapshot, response, reflection == null ? null : "weekly:" + reflection.getId(),
                DeliveryLanguage.forLanguage(user.getLanguage()))
        );
    }

    private String writeSnapshot(WeeklySummarySnapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize weekly summary snapshot", exception);
        }
    }

    public LocalDate latestCompletedWeekEnd(User user, LocalDate date) {
        return PlanningWeekService.period(user, date).start().minusDays(1);
    }

    public LocalDate latestClosedOutcomeWeekEnd(User user, LocalDate date) {
        return latestCompletedWeekEnd(user, date.minusDays(2));
    }

    public void requireOwner(User user) {
        if (!user.getEmail().equalsIgnoreCase(properties.weeklySummary().ownerEmail())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        }
    }

    private void requireEnabled() {
        if (!properties.weeklySummary().enabled()) {
            throw new BadRequestException("Weekly summary email is disabled");
        }
    }
}
