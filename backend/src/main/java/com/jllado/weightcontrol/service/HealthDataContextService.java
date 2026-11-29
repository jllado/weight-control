package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionSection;

import static com.jllado.weightcontrol.api.dto.HealthDataContextDtos.*;
import com.jllado.weightcontrol.api.dto.CoachDtos;
import com.jllado.weightcontrol.api.dto.ProgressPhotoDtos.ProgressPhotoSetResponse;
import com.jllado.weightcontrol.domain.BackPainEpisode;
import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.domain.CoachDomain;
import com.jllado.weightcontrol.domain.CoachNote;
import com.jllado.weightcontrol.domain.CoachingPlan;
import com.jllado.weightcontrol.domain.DashboardReflection;
import com.jllado.weightcontrol.domain.DailyStatus;
import com.jllado.weightcontrol.domain.DecisionOutcome;
import com.jllado.weightcontrol.domain.DecisionOutcomeType;
import com.jllado.weightcontrol.domain.HealthConstraint;
import com.jllado.weightcontrol.domain.LipidPanel;
import com.jllado.weightcontrol.domain.Mood;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.RoutineCadence;
import com.jllado.weightcontrol.util.RoutinePeriods;
import com.jllado.weightcontrol.domain.RoutineCheckin;
import com.jllado.weightcontrol.domain.Sickness;
import com.jllado.weightcontrol.domain.Sleep;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.Weight;
import com.jllado.weightcontrol.domain.Workout;
import com.jllado.weightcontrol.domain.WorkoutLine;
import com.jllado.weightcontrol.domain.ExerciseType;
import com.jllado.weightcontrol.domain.WorkoutSegment;
import com.jllado.weightcontrol.repository.BackPainEpisodeRepository;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.repository.CoachingPlanRepository;
import com.jllado.weightcontrol.repository.CoachNoteRepository;
import com.jllado.weightcontrol.repository.DailyStatusRepository;
import com.jllado.weightcontrol.repository.DashboardReflectionRepository;
import com.jllado.weightcontrol.repository.DecisionOutcomeRepository;
import com.jllado.weightcontrol.repository.HealthConstraintRepository;
import com.jllado.weightcontrol.repository.LipidPanelRepository;
import com.jllado.weightcontrol.repository.MoodRepository;
import com.jllado.weightcontrol.repository.RoutineCheckinRepository;
import com.jllado.weightcontrol.repository.RoutineRepository;
import com.jllado.weightcontrol.repository.SicknessRepository;
import com.jllado.weightcontrol.repository.SleepRepository;
import com.jllado.weightcontrol.repository.WeightRepository;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import com.jllado.weightcontrol.util.DateTimes;
import com.jllado.weightcontrol.util.Numbers;
import jakarta.transaction.Transactional;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import com.jllado.weightcontrol.domain.WorkoutAssessment;
import com.jllado.weightcontrol.repository.WorkoutAssessmentRepository;

@Service
@Transactional
public class HealthDataContextService {

    static final int REFLECTION_CONTEXT_DAYS = 90;
    static final int DEFAULT_RECORDS_PAGE_SIZE = 25;
    static final int MAX_RECORDS_PAGE_SIZE = 50;
    private static final int REFLECTION_DETAILED_DAYS = 30;

    private final DashboardReflectionRepository reflectionRepository;
    private final DailyStatusRepository dailyStatusRepository;
    private final WeightRepository weightRepository;
    private final WeightService weightService;
    private final BloodPressureRepository bloodPressureRepository;
    private final LipidPanelRepository lipidPanelRepository;
    private final MoodRepository moodRepository;
    private final SleepRepository sleepRepository;
    private final CalorieService calorieService;
    private final MealService mealService;
    private final DishRecipeService dishRecipeService;
    private final CatalogFoodService catalogFoodService;
    private final NutritionService nutritionService;
    private final NutrientTargetService nutrientTargetService;
    private final FastingPeriodService fastingPeriodService;
    private final WorkoutRepository workoutRepository;
    private final SicknessRepository sicknessRepository;
    private final BackPainEpisodeRepository backPainEpisodeRepository;
    private final DecisionOutcomeRepository decisionOutcomeRepository;
    private final HealthConstraintRepository healthConstraintRepository;
    private final CoachingPlanRepository coachingPlanRepository;
    private final RoutineRepository routineRepository;
    private final RoutineCheckinRepository routineCheckinRepository;
    private final DecisionOutcomeService decisionOutcomeService;
    private final WeeklyMetricsCalculator weeklyMetricsCalculator;
    private final ProgressPhotoService progressPhotoService;
    private final PersonalRecordService personalRecordService;
    private final UrgePauseService urgePauseService;
    private final WorkoutPlanService workoutPlanService;
    private final WorkoutAssessmentRepository workoutAssessmentRepository;
    private final CoachNoteRepository coachNoteRepository;
    private final WeeklyCaloriePlanService weeklyCaloriePlanService;

    public HealthDataContextService(
        DashboardReflectionRepository reflectionRepository,
        DailyStatusRepository dailyStatusRepository,
        WeightRepository weightRepository,
        WeightService weightService,
        BloodPressureRepository bloodPressureRepository,
        LipidPanelRepository lipidPanelRepository,
        MoodRepository moodRepository,
        SleepRepository sleepRepository,
        CalorieService calorieService,
        MealService mealService,
        DishRecipeService dishRecipeService,
        CatalogFoodService catalogFoodService,
        NutritionService nutritionService,
        NutrientTargetService nutrientTargetService,
        FastingPeriodService fastingPeriodService,
        WorkoutRepository workoutRepository,
        SicknessRepository sicknessRepository,
        BackPainEpisodeRepository backPainEpisodeRepository,
        DecisionOutcomeRepository decisionOutcomeRepository,
        HealthConstraintRepository healthConstraintRepository,
        CoachingPlanRepository coachingPlanRepository,
        RoutineRepository routineRepository,
        RoutineCheckinRepository routineCheckinRepository,
        DecisionOutcomeService decisionOutcomeService,
        WeeklyMetricsCalculator weeklyMetricsCalculator,
        ProgressPhotoService progressPhotoService,
        PersonalRecordService personalRecordService,
        UrgePauseService urgePauseService,
        WorkoutPlanService workoutPlanService,
        WorkoutAssessmentRepository workoutAssessmentRepository,
        CoachNoteRepository coachNoteRepository,
        WeeklyCaloriePlanService weeklyCaloriePlanService
    ) {
        this.reflectionRepository = reflectionRepository;
        this.dailyStatusRepository = dailyStatusRepository;
        this.weightRepository = weightRepository;
        this.weightService = weightService;
        this.bloodPressureRepository = bloodPressureRepository;
        this.lipidPanelRepository = lipidPanelRepository;
        this.moodRepository = moodRepository;
        this.sleepRepository = sleepRepository;
        this.calorieService = calorieService;
        this.mealService = mealService;
        this.dishRecipeService = dishRecipeService;
        this.catalogFoodService = catalogFoodService;
        this.nutritionService = nutritionService;
        this.nutrientTargetService = nutrientTargetService;
        this.fastingPeriodService = fastingPeriodService;
        this.workoutRepository = workoutRepository;
        this.sicknessRepository = sicknessRepository;
        this.backPainEpisodeRepository = backPainEpisodeRepository;
        this.decisionOutcomeRepository = decisionOutcomeRepository;
        this.healthConstraintRepository = healthConstraintRepository;
        this.coachingPlanRepository = coachingPlanRepository;
        this.routineRepository = routineRepository;
        this.routineCheckinRepository = routineCheckinRepository;
        this.decisionOutcomeService = decisionOutcomeService;
        this.weeklyMetricsCalculator = weeklyMetricsCalculator;
        this.progressPhotoService = progressPhotoService;
        this.personalRecordService = personalRecordService;
        this.urgePauseService = urgePauseService;
        this.workoutPlanService = workoutPlanService;
        this.workoutAssessmentRepository = workoutAssessmentRepository;
        this.coachNoteRepository = coachNoteRepository;
        this.weeklyCaloriePlanService = weeklyCaloriePlanService;
    }

    public CoachDtos.CoachCatalogResponse getCoachCatalog(User user) {
        return getCoachCatalog(user, OffsetDateTime.now(DateTimes.USER_ZONE).withNano(0));
    }

    CoachDtos.CoachCatalogResponse getCoachCatalog(User user, OffsetDateTime currentLocalDateTime) {
        return new CoachDtos.CoachCatalogResponse(
            DateTimes.USER_ZONE.getId(),
            currentLocalDateTime,
            user.getLastCompletedDashboardDate(),
            EnumSet.allOf(CoachDomain.class).stream().map(domain -> getDomainAvailability(user, domain)).toList()
        );
    }

    public CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains
    ) {
        return getHealthContext(user, from, to, domains, 0, DEFAULT_RECORDS_PAGE_SIZE);
    }

    public CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains,
        int recordsPage,
        int recordsPageSize
    ) {
        return getHealthContext(user, from, to, domains, recordsPage, recordsPageSize, null, false);
    }

    public CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains,
        int recordsPage,
        int recordsPageSize,
        String foodQuery
    ) {
        return getHealthContext(user, from, to, domains, recordsPage, recordsPageSize, foodQuery, false);
    }

    public CoachDtos.CoachContextResponse getHealthContext(
        User user, LocalDate from, LocalDate to, Set<CoachDomain> domains,
        int recordsPage, int recordsPageSize, String foodQuery, boolean includeMealPreparation
    ) {
        return getHealthContext(
            user,
            from,
            to,
            domains,
            recordsPage,
            recordsPageSize,
            foodQuery,
            includeMealPreparation,
            OffsetDateTime.now(DateTimes.USER_ZONE).withNano(0)
        );
    }

    CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains,
        OffsetDateTime currentLocalDateTime
    ) {
        return getHealthContext(user, from, to, domains, 0, DEFAULT_RECORDS_PAGE_SIZE, currentLocalDateTime);
    }

    CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains,
        int recordsPage,
        int recordsPageSize,
        OffsetDateTime currentLocalDateTime
    ) {
        return getHealthContext(user, from, to, domains, recordsPage, recordsPageSize, null, false, currentLocalDateTime);
    }

    private CoachDtos.CoachContextResponse getHealthContext(
        User user,
        LocalDate from,
        LocalDate to,
        Set<CoachDomain> domains,
        int recordsPage,
        int recordsPageSize,
        String foodQuery,
        boolean includeMealPreparation,
        OffsetDateTime currentLocalDateTime
    ) {
        validateCoachContextRange(from, to, domains, currentLocalDateTime.toLocalDate());
        validateRecordsPage(recordsPage, recordsPageSize);
        Map<CoachDomain, Object> data = new LinkedHashMap<>();
        EnumSet.copyOf(domains).forEach(domain -> data.put(
            domain,
            getDomainContext(user, domain, from, to, currentLocalDateTime.toLocalDate(), recordsPage, recordsPageSize, foodQuery, includeMealPreparation)
        ));
        LocalDate lastCompletedDate = user.getLastCompletedDashboardDate();
        return new CoachDtos.CoachContextResponse(
            DateTimes.USER_ZONE.getId(),
            currentLocalDateTime,
            from,
            to,
            lastCompletedDate,
            lastCompletedDate != null && !to.isAfter(lastCompletedDate),
            new CoachDtos.CoachDataSemantics(true, true, true, true),
            data
        );
    }

    private void validateRecordsPage(int recordsPage, int recordsPageSize) {
        if (recordsPage < 0) {
            throw new BadRequestException("Records page cannot be negative");
        }
        if (recordsPageSize < 1 || recordsPageSize > MAX_RECORDS_PAGE_SIZE) {
            throw new BadRequestException("Records page size must be between 1 and " + MAX_RECORDS_PAGE_SIZE);
        }
    }

    private void validateCoachContextRange(LocalDate from, LocalDate to, Set<CoachDomain> domains, LocalDate currentDate) {
        if (domains.isEmpty()) {
            throw new BadRequestException("At least one Coach domain is required");
        }
        validateCoachDateRange(from, to, currentDate);
    }

    public void validateCoachDateRange(LocalDate from, LocalDate to) {
        validateCoachDateRange(from, to, LocalDate.now(DateTimes.USER_ZONE));
    }

    private void validateCoachDateRange(LocalDate from, LocalDate to, LocalDate currentDate) {
        if (from.isAfter(to)) {
            throw new BadRequestException("Coach context start date must not be after the end date");
        }
        if (ChronoUnit.DAYS.between(from, to) >= REFLECTION_CONTEXT_DAYS) {
            throw new BadRequestException("Coach context cannot exceed 90 inclusive days");
        }
        if (to.isAfter(currentDate)) {
            throw new BadRequestException("Coach context end date cannot be in the future");
        }
    }

    private CoachDtos.DomainAvailability getDomainAvailability(User user, CoachDomain domain) {
        return switch (domain) {
            case PROFILE -> availability(domain, 1, null, null);
            case BODY -> availability(
                domain,
                weightRepository.countByUser(user),
                weightRepository.findFirstByUserOrderByMeasuredAtAsc(user)
                    .map(weight -> DateTimes.toLocalDate(weight.getMeasuredAt())).orElse(null),
                weightRepository.findFirstByUserOrderByMeasuredAtDesc(user)
                    .map(weight -> DateTimes.toLocalDate(weight.getMeasuredAt())).orElse(null)
            );
            case VITALS -> vitalsAvailability(user);
            case NUTRITION -> nutritionAvailability(user);
            case DISHES -> availability(domain, dishRecipeService.count(user), null, null);
            case FOODS -> availability(domain, catalogFoodService.count(user), null, null);
            case WORKOUT_PLAN -> availability(domain, workoutPlanService.current(user).isPresent() ? 1 : 0, null, null);
            case TRAINING -> availability(
                domain,
                workoutRepository.countByUser(user),
                workoutRepository.findFirstByUserOrderByWorkoutDateAsc(user).map(Workout::getWorkoutDate).orElse(null),
                workoutRepository.findFirstByUserOrderByWorkoutDateDesc(user).map(Workout::getWorkoutDate).orElse(null)
            );
            case RECOVERY -> recoveryAvailability(user);
            case BEHAVIOR -> behaviorAvailability(user);
            case HEALTH_EVENTS -> healthEventsAvailability(user);
            case HEALTH_CONSTRAINTS -> availability(
                domain,
                healthConstraintRepository.countByUser(user),
                healthConstraintRepository.findFirstByUserOrderByStartDateAscIdAsc(user)
                    .map(HealthConstraint::getStartDate).orElse(null),
                healthConstraintRepository.findFirstByUserOrderByStartDateDescIdDesc(user)
                    .map(HealthConstraint::getStartDate).orElse(null)
            );
            case ACTIVE_PLAN -> coachingPlanRepository.findByUser(user)
                .map(plan -> availability(domain, 1, plan.getStartDate(), plan.getStartDate()))
                .orElseGet(() -> availability(domain, 0, null, null));
            case DECISIONS -> availability(
                domain,
                decisionOutcomeRepository.countByUser(user),
                decisionOutcomeRepository.findFirstByUserOrderByOutcomeDateAscIdAsc(user)
                    .map(DecisionOutcome::getOutcomeDate).orElse(null),
                decisionOutcomeRepository.findFirstByUserOrderByOutcomeDateDescIdDesc(user)
                    .map(DecisionOutcome::getOutcomeDate).orElse(null)
            );
            case RECORDS -> {
                PersonalRecordService.CoachRecordAvailability records = personalRecordService.coachAvailability(user);
                yield availability(domain, records.recordCount(), records.firstDate(), records.lastDate());
            }
            case REFLECTIONS -> availability(
                domain,
                reflectionRepository.countByUser(user),
                reflectionRepository.findFirstByUserOrderByReflectionDateAsc(user)
                    .map(DashboardReflection::getReflectionDate).orElse(null),
                reflectionRepository.findFirstByUserOrderByReflectionDateDesc(user)
                    .map(DashboardReflection::getReflectionDate).orElse(null)
            );
            case PROGRESS_PHOTOS -> progressPhotosAvailability(user);
            case COACH_NOTES -> availability(domain, coachNoteRepository.countByUser(user), coachNoteRepository.findFirstByUserOrderByNoteDateAscIdAsc(user).map(CoachNote::getNoteDate).orElse(null), coachNoteRepository.findFirstByUserOrderByNoteDateDescIdDesc(user).map(CoachNote::getNoteDate).orElse(null));
        };
    }

    private CoachDtos.DomainAvailability progressPhotosAvailability(User user) {
        List<ProgressPhotoSetResponse> photoSets = progressPhotoService.findAll(user);
        if (photoSets.isEmpty()) {
            return availability(CoachDomain.PROGRESS_PHOTOS, 0, null, null);
        }
        return availability(
            CoachDomain.PROGRESS_PHOTOS,
            photoSets.size(),
            photoSets.get(photoSets.size() - 1).date(),
            photoSets.get(0).date()
        );
    }

    private CoachDtos.DomainAvailability recoveryAvailability(User user) {
        LocalDate firstMoodDate = moodRepository.findFirstByUserOrderByMoodDateAsc(user).map(Mood::getMoodDate).orElse(null);
        LocalDate firstSleepDate = sleepRepository.findFirstByUserOrderBySleepDateAsc(user).map(Sleep::getSleepDate).orElse(null);
        LocalDate lastMoodDate = moodRepository.findFirstByUserOrderByMoodDateDesc(user).map(Mood::getMoodDate).orElse(null);
        LocalDate lastSleepDate = sleepRepository.findFirstByUserOrderBySleepDateDesc(user).map(Sleep::getSleepDate).orElse(null);
        return availability(
            CoachDomain.RECOVERY,
            moodRepository.countByUser(user) + sleepRepository.countByUser(user),
            earliest(firstMoodDate, firstSleepDate),
            latest(lastMoodDate, lastSleepDate)
        );
    }

    private CoachDtos.DomainAvailability nutritionAvailability(User user) {
        return availability(
            CoachDomain.NUTRITION,
            mealService.count(user) + fastingPeriodService.count(user),
            earliest(
                mealService.findFirstRecordedDate(user).orElse(null),
                fastingPeriodService.findFirstRecordedDate(user).orElse(null)
            ),
            latest(
                mealService.findLastRecordedDate(user).orElse(null),
                fastingPeriodService.findLastRecordedDate(user).orElse(null)
            )
        );
    }

    private CoachDtos.DomainAvailability vitalsAvailability(User user) {
        LocalDate firstBloodPressureDate = bloodPressureRepository.findFirstByUserOrderByMeasuredAtAsc(user)
            .map(bloodPressure -> DateTimes.toLocalDate(bloodPressure.getMeasuredAt())).orElse(null);
        LocalDate lastBloodPressureDate = bloodPressureRepository.findFirstByUserOrderByMeasuredAtDesc(user)
            .map(bloodPressure -> DateTimes.toLocalDate(bloodPressure.getMeasuredAt())).orElse(null);
        LocalDate firstLipidPanelDate = lipidPanelRepository.findFirstByUserOrderByPanelDateAsc(user)
            .map(LipidPanel::getPanelDate).orElse(null);
        LocalDate lastLipidPanelDate = lipidPanelRepository.findFirstByUserOrderByPanelDateDesc(user)
            .map(LipidPanel::getPanelDate).orElse(null);
        return availability(
            CoachDomain.VITALS,
            bloodPressureRepository.countByUser(user) + lipidPanelRepository.countByUser(user),
            earliest(firstBloodPressureDate, firstLipidPanelDate),
            latest(lastBloodPressureDate, lastLipidPanelDate)
        );
    }

    private CoachDtos.DomainAvailability behaviorAvailability(User user) {
        var pauses = urgePauseService.availability(user);
        LocalDate firstStatusDate = dailyStatusRepository.findFirstByUserOrderByStatusDateAsc(user).map(DailyStatus::getStatusDate).orElse(null);
        LocalDate firstRoutineDate = routineRepository.findFirstByUserOrderByStartDateAsc(user).map(routine -> DateTimes.toLocalDate(routine.getStartDate())).orElse(null);
        LocalDate firstCheckinDate = routineCheckinRepository.findFirstByRoutineUserOrderByCheckedAtAsc(user).map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt())).orElse(null);
        LocalDate lastStatusDate = dailyStatusRepository.findFirstByUserOrderByStatusDateDesc(user).map(DailyStatus::getStatusDate).orElse(null);
        LocalDate lastRoutineStartDate = routineRepository.findFirstByUserOrderByStartDateDesc(user).map(routine -> DateTimes.toLocalDate(routine.getStartDate())).orElse(null);
        LocalDate lastRoutineRecordedDate = routineRepository.findFirstByUserAndLastTimeDateIsNotNullOrderByLastTimeDateDesc(user).map(routine -> DateTimes.toLocalDate(routine.getLastTimeDate())).orElse(null);
        LocalDate lastCheckinDate = routineCheckinRepository.findFirstByRoutineUserOrderByCheckedAtDesc(user).map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt())).orElse(null);
        return availability(CoachDomain.BEHAVIOR, dailyStatusRepository.countByUser(user) + routineRepository.countByUser(user) + routineCheckinRepository.countByRoutineUser(user) + pauses.recordCount(), earliest(firstStatusDate, firstRoutineDate, firstCheckinDate, pauses.firstDate()), latest(lastStatusDate, lastRoutineStartDate, lastRoutineRecordedDate, lastCheckinDate, pauses.lastDate()));
    }

    private CoachDtos.DomainAvailability healthEventsAvailability(User user) {
        LocalDate firstSicknessDate = sicknessRepository.findFirstByUserOrderBySicknessDateAsc(user)
            .map(Sickness::getSicknessDate).orElse(null);
        LocalDate firstBackPainDate = backPainEpisodeRepository.findFirstByUserOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user)
            .map(BackPainEpisode::getEpisodeDate).orElse(null);
        LocalDate lastSicknessDate = sicknessRepository.findFirstByUserOrderBySicknessDateDesc(user)
            .map(Sickness::getSicknessDate).orElse(null);
        LocalDate lastBackPainDate = backPainEpisodeRepository.findFirstByUserOrderByEpisodeDateDescEpisodeTimeDescIdDesc(user)
            .map(BackPainEpisode::getEpisodeDate).orElse(null);
        return availability(
            CoachDomain.HEALTH_EVENTS,
            sicknessRepository.countByUser(user) + backPainEpisodeRepository.countByUser(user),
            earliest(firstSicknessDate, firstBackPainDate),
            latest(lastSicknessDate, lastBackPainDate)
        );
    }

    private CoachDtos.DomainAvailability availability(
        CoachDomain domain,
        long recordCount,
        LocalDate firstDate,
        LocalDate lastDate
    ) {
        return new CoachDtos.DomainAvailability(domain, recordCount, firstDate, lastDate);
    }

    private LocalDate earliest(LocalDate... dates) {
        return java.util.Arrays.stream(dates).filter(java.util.Objects::nonNull).min(LocalDate::compareTo).orElse(null);
    }

    private LocalDate latest(LocalDate... dates) {
        return java.util.Arrays.stream(dates).filter(java.util.Objects::nonNull).max(LocalDate::compareTo).orElse(null);
    }

    private Object getDomainContext(
        User user,
        CoachDomain domain,
        LocalDate from,
        LocalDate to,
        LocalDate currentDate,
        int recordsPage,
        int recordsPageSize,
        String foodQuery,
        boolean includeMealPreparation
    ) {
        return switch (domain) {
            case PROFILE -> toProfileData(user, currentDate, from, to, weeklyCaloriePlanService.effectiveTargets(user, from, to));
            case BODY -> bodyContext(user, from, to);
            case VITALS -> vitalsContext(user, from, to);
            case NUTRITION -> nutritionContext(user, from, to);
            case DISHES -> new CoachDtos.DishesContext(dishRecipeService.findAll(user).stream().map(CoachDtos.SavedDishData::from).toList());
            case FOODS -> {
                var found = catalogFoodService.searchForCoach(user, foodQuery);
                yield new CoachDtos.FoodsContext(
                    found.foods().stream().map(CoachDtos.NutritionDishData::from).toList(),
                    found.query(), found.hasMore(), found.preview(), includeMealPreparation ? mealPreparation() : null
                );
            }
            case WORKOUT_PLAN -> new CoachDtos.WorkoutPlanContext(workoutPlanService.current(user).map(CoachDtos.PlannedWeek::from).orElse(null));
            case TRAINING -> trainingContext(user, from, to);
            case RECOVERY -> recoveryContext(user, from, to);
            case BEHAVIOR -> behaviorContext(user, from, to);
            case HEALTH_EVENTS -> healthEventsContext(user, from, to);
            case HEALTH_CONSTRAINTS -> healthConstraintsContext(user, from, to);
            case ACTIVE_PLAN -> activePlanContext(user);
            case DECISIONS -> decisionsContext(user, from, to);
            case RECORDS -> personalRecordService.coachContext(user, from, to, recordsPage, recordsPageSize);
            case REFLECTIONS -> reflectionsContext(user, from, to);
            case PROGRESS_PHOTOS -> new CoachDtos.ProgressPhotosContext(progressPhotoService.findBetween(user, from, to));
            case COACH_NOTES -> new CoachDtos.CoachNotesContext(coachNoteRepository.findByUserAndNoteDateBetweenOrderByNoteDateAscIdAsc(user, from, to).stream().map(note -> new CoachDtos.CoachNoteData(note.getNoteDate(), note.getContent())).toList());
        };
    }

    private CoachDtos.MealPreparation mealPreparation() {
        try {
            return new CoachDtos.MealPreparation(new ClassPathResource("coach/prepare_meal.py").getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the bundled meal preparation program", e);
        }
    }

    private CoachDtos.BodyContext bodyContext(User user, LocalDate from, LocalDate to) {
        List<CoachDtos.BodyMeasurementData> measurements = weightRepository
            .findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(
                user,
                DateTimes.startOfDay(from),
                DateTimes.startOfDay(to.plusDays(1))
            ).stream()
            .map(weight -> toCoachBodyMeasurementData(user, weight))
            .toList();
        return new CoachDtos.BodyContext(measurements);
    }

    private CoachDtos.VitalsContext vitalsContext(User user, LocalDate from, LocalDate to) {
        List<BloodPressureData> bloodPressures = bloodPressureRepository
            .findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(
                user,
                DateTimes.startOfDay(from),
                DateTimes.startOfDay(to.plusDays(1))
            ).stream()
            .map(this::toBloodPressureData)
            .toList();
        List<CoachDtos.LipidPanelData> lipidPanels = lipidPanelRepository
            .findByUserAndPanelDateBetweenOrderByPanelDateAsc(user, from, to).stream()
            .map(this::toCoachLipidPanelData)
            .toList();
        return new CoachDtos.VitalsContext(bloodPressures, lipidPanels);
    }

    private CoachDtos.LipidPanelData toCoachLipidPanelData(LipidPanel panel) {
        return new CoachDtos.LipidPanelData(
            panel.getPanelDate(),
            panel.getTotalCholesterol(),
            panel.getHdlCholesterol(),
            panel.getLdlCholesterol(),
            panel.getTriglycerides()
        );
    }

    private CoachDtos.NutritionContext nutritionContext(User user, LocalDate from, LocalDate to) {
        return new CoachDtos.NutritionContext(
            nutritionService.findBetween(user, from, to).stream()
                .map(summary -> new CoachDtos.NutritionDailyTotalData(
                    summary.date(),
                    summary.calories(),
                    summary.proteinGrams(),
                    summary.carbohydrateGrams(),
                    summary.fatGrams(),
                    summary.macrosComplete(), summary.nutrients(), summary.completed(), summary.macroTargets()
                ))
                .toList(),
            nutrientTargetService.resolve(user, to),
            weeklyCaloriePlanService.effectiveTargets(user, from, to).stream()
                .map(target -> new PlannedCalorieTargetData(target.date(), target.calories(), target.weeklyAverageMaximum())).toList(),
            user.getWeeklyAverageCalorieMaximum(), planningPeriods(user, from, to)
        );
    }

    private List<PlanningPeriodData> planningPeriods(User user, LocalDate from, LocalDate to) {
        var periods = new java.util.ArrayList<PlanningPeriodData>();
        for (LocalDate date = from; !date.isAfter(to); ) {
            var period = PlanningWeekService.period(user, date);
            periods.add(new PlanningPeriodData(period.start(), period.end(), period.transition()));
            date = period.end().plusDays(1);
        }
        return periods;
    }

    private CoachDtos.TrainingContext trainingContext(User user, LocalDate from, LocalDate to) {
        List<Workout> workouts = workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, from, to);
        Map<String, List<WorkoutLine>> linesByExercise = workouts.stream()
            .flatMap(workout -> workout.getLines().stream())
            .filter(line -> line.getExercise().getExerciseType() == ExerciseType.TRAINING)
            .collect(Collectors.groupingBy(line -> line.getExercise().getName(), LinkedHashMap::new, Collectors.toList()));
        var assessments = workoutAssessmentRepository.findByUserAndWorkoutDateIn(user, workouts.stream().map(Workout::getWorkoutDate).distinct().toList()).stream()
            .collect(Collectors.toMap(WorkoutAssessment::getWorkoutDate, assessment -> new CoachDtos.WorkoutAssessmentSummary(assessment.getGoalAlignmentScore(), assessment.getEstimatedTrainingDemandScore(), assessment.getRationale(), assessment.getStrength(), assessment.getImprovement(), assessment.getNextWorkoutAction(), assessment.getGoalSnapshot())));
        return new CoachDtos.TrainingContext(
            workouts.stream().collect(Collectors.groupingBy(Workout::getWorkoutDate, LinkedHashMap::new, Collectors.toList())).entrySet().stream()
                .map(entry -> new CoachDtos.CoachWorkoutDayData(entry.getKey(), entry.getValue().stream().map(this::toCoachWorkoutData).toList(), assessments.get(entry.getKey()))).toList(),
            linesByExercise.entrySet().stream().map(entry -> toWorkoutExerciseData(entry.getKey(), entry.getValue())).toList()
        );
    }

    private CoachDtos.RecoveryContext recoveryContext(User user, LocalDate from, LocalDate to) {
        List<MoodData> moods = moodRepository.findByUserAndMoodDateBetweenOrderByMoodDateAsc(user, from, to).stream()
            .map(this::toMoodData)
            .toList();
        List<SleepData> sleeps = sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(user, from, to).stream()
            .map(this::toSleepData)
            .toList();
        return new CoachDtos.RecoveryContext(
            moods,
            sleeps,
            CoachDtos.RecoveryContext.MINIMUM_TIME_IN_BED_SECONDS,
            CoachDtos.RecoveryContext.MINIMUM_TOTAL_SLEEP_SECONDS
        );
    }

    private CoachDtos.BehaviorContext behaviorContext(User user, LocalDate from, LocalDate to) {
        List<CoachDtos.CoachDailyStatusData> statuses = dailyStatusRepository
            .findByUserAndStatusDateBetweenOrderByStatusDateAsc(user, from, to).stream()
            .map(status -> toCoachDailyStatusData(status, user.getLastCompletedDashboardDate()))
            .toList();
        List<CoachDtos.CoachRoutineData> routines = getCoachRoutines(user, from, to);
        return new CoachDtos.BehaviorContext(statuses,
            routines.stream().filter(routine -> routine.cadence() == RoutineCadence.DAILY).map(CoachDtos.CoachRoutineData::evidence).toList(),
            urgePauseService.context(user, from, to),
            routines.stream().filter(routine -> routine.cadence() == RoutineCadence.WEEKLY).map(CoachDtos.CoachRoutineData::evidence).toList());
    }

    public List<CoachDtos.CoachRoutineData> getCoachRoutines(User user, LocalDate from, LocalDate to) {
        return routineRepository.findByUserOrderByStartDateAsc(user).stream()
            .filter(routine -> !DateTimes.toLocalDate(routine.getStartDate()).isAfter(to))
            .map(routine -> toCoachRoutineData(routine, from, to)).toList();
    }

    private CoachDtos.HealthEventsContext healthEventsContext(User user, LocalDate from, LocalDate to) {
        List<SicknessData> sicknesses = sicknessRepository
            .findByUserAndSicknessDateBetweenOrderBySicknessDateAsc(user, from, to).stream()
            .map(this::toSicknessData)
            .toList();
        var episodes = backPainEpisodeRepository.findByUserAndEpisodeDateBetweenOrderByEpisodeDateAscEpisodeTimeAscIdAsc(user, from, to);
        if (episodes.isEmpty()) return new CoachDtos.HealthEventsContext(sicknesses, List.of());
        var first = episodes.getFirst().getEpisodeDate();
        var last = episodes.getLast().getEpisodeDate();
        var workouts = workoutRepository.findTimingForCheckins(user, first, last, first.atStartOfDay(DateTimes.USER_ZONE).toInstant());
        var byDate = episodes.stream().map(BackPainEpisode::getEpisodeDate).distinct().collect(Collectors.toMap(Function.identity(),
            date -> workouts.stream().filter(session -> session.touchesDate(date)).toList()));
        var checkins = episodes.stream().map(episode -> toBackPainEpisodeData(episode, byDate.get(episode.getEpisodeDate()))).toList();
        return new CoachDtos.HealthEventsContext(sicknesses, checkins);
    }

    private CoachDtos.HealthConstraintsContext healthConstraintsContext(User user, LocalDate from, LocalDate to) {
        return new CoachDtos.HealthConstraintsContext(
            healthConstraintRepository.findActiveOverlapping(user, from, to).stream()
                .map(constraint -> new CoachDtos.HealthConstraintData(
                    constraint.getType(),
                    constraint.getTitle(),
                    constraint.getDetails(),
                    constraint.getSource(),
                    constraint.getStartDate(),
                    constraint.getEndDate()
                ))
                .toList()
        );
    }

    private CoachDtos.ActivePlanContext activePlanContext(User user) {
        return new CoachDtos.ActivePlanContext(
            coachingPlanRepository.findByUser(user).map(this::toCoachingPlanData).orElse(null)
        );
    }

    private CoachDtos.DecisionsContext decisionsContext(User user, LocalDate from, LocalDate to) {
        List<DecisionOutcome> decisions = decisionOutcomeRepository
            .findByUserAndOutcomeDateBetweenOrderByOutcomeDateAscIdAsc(user, from, to);
        long wins = decisions.stream().filter(decision -> decision.getOutcome() == DecisionOutcomeType.WIN).count();
        long misses = decisions.size() - wins;
        BigDecimal winRate = decisions.isEmpty() ? null : Numbers.percentage(wins, decisions.size());
        int endingWinStreak = 0;
        for (int index = decisions.size() - 1; index >= 0 && decisions.get(index).getOutcome() == DecisionOutcomeType.WIN; index--) {
            endingWinStreak++;
        }
        List<CoachDtos.DecisionData> outcomes = decisions.stream()
            .map(decision -> new CoachDtos.DecisionData(decision.getOutcomeDate(), decision.getOutcome(), decision.getReason()))
            .toList();
        return new CoachDtos.DecisionsContext(
            outcomes,
            new CoachDtos.DecisionRangeSummary(wins, misses, winRate, endingWinStreak)
        );
    }

    private CoachDtos.ReflectionsContext reflectionsContext(User user, LocalDate from, LocalDate to) {
        return new CoachDtos.ReflectionsContext(
            reflectionRepository.findByUserAndReflectionDateBetweenOrderByReflectionDateAsc(user, from, to).stream()
                .map(this::toRecentReflectionData)
                .toList()
        );
    }

    public ReflectionContext getReflectionContext(User user, LocalDate selectedDate) {
        return getReflectionContext(user, selectedDate, null);
    }

    ReflectionContext getReflectionContext(User user, LocalDate selectedDate, DailyStatus selectedStatus) {
        LocalDate contextStart = selectedDate.minusDays(REFLECTION_CONTEXT_DAYS - 1L);
        LocalDate detailedStart = selectedDate.minusDays(REFLECTION_DETAILED_DAYS - 1L);
        LocalDate baselineEnd = detailedStart.minusDays(1);
        LocalDate dataStart = WeeklyMetricsCalculator.comparisonPeriods(user, selectedDate).yearAgo().start();
        OffsetDateTime dataStartTime = DateTimes.startOfDay(dataStart);
        OffsetDateTime selectedEndExclusive = DateTimes.startOfDay(selectedDate.plusDays(1));

        List<DailyStatus> statuses = dailyStatusRepository.findByUserAndStatusDateBetweenOrderByStatusDateAsc(user, dataStart, selectedDate);
        if (selectedStatus != null && selectedStatus.getId() == null) {
            statuses = new ArrayList<>(statuses);
            statuses.add(selectedStatus);
        }
        List<Weight> weights = weightRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, dataStartTime, selectedEndExclusive);
        List<BloodPressure> bloodPressures = bloodPressureRepository.findByUserAndMeasuredAtGreaterThanEqualAndMeasuredAtLessThanOrderByMeasuredAtAsc(user, dataStartTime, selectedEndExclusive);
        List<Mood> moods = moodRepository.findByUserAndMoodDateBetweenOrderByMoodDateAsc(user, dataStart, selectedDate);
        List<Sleep> sleeps = sleepRepository.findByUserAndSleepDateBetweenOrderBySleepDateAsc(user, dataStart, selectedDate);
        List<CalorieService.DailyCalories> calories = calorieService.findBetween(user, dataStart, selectedDate);
        List<Workout> workouts = workoutRepository.findByUserAndWorkoutDateBetweenOrderByWorkoutDateAsc(user, dataStart, selectedDate);
        List<Sickness> sicknesses = sicknessRepository.findByUserAndSicknessDateBetweenOrderBySicknessDateAsc(user, dataStart, selectedDate);
        List<DecisionOutcome> decisions = decisionOutcomeRepository.findByUserAndOutcomeDateBetweenOrderByOutcomeDateAscIdAsc(user, dataStart, selectedDate);
        List<RecentReflectionData> recentReflections = reflectionRepository
            .findTop7ByUserAndReflectionDateBeforeOrderByReflectionDateDesc(user, selectedDate).stream()
            .map(this::toRecentReflectionData)
            .toList();
        List<Routine> routines = routineRepository.findByUserOrderByStartDateAsc(user).stream()
            .filter(routine -> !DateTimes.toLocalDate(routine.getStartDate()).isAfter(selectedDate))
            .toList();
        Map<Routine, List<RoutineCheckin>> checkins = routines.stream().collect(Collectors.toMap(
            Function.identity(),
            routine -> routineCheckinRepository.findByRoutineAndCheckedAtBetweenOrderByCheckedAtAsc(routine, dataStartTime, selectedEndExclusive)
        ));
        List<RoutineCheckin> routineCheckins = checkins.entrySet().stream().filter(entry -> entry.getKey().getCadence() == RoutineCadence.DAILY).flatMap(entry -> entry.getValue().stream()).toList();
        var datedTargets = weeklyCaloriePlanService.effectiveTargets(user, dataStart, selectedDate);
        WeeklyMetricsCalculator.Input weeklyMetricsInput = new WeeklyMetricsCalculator.Input(
            statuses,
            weights,
            bloodPressures,
            moods,
            sleeps,
            calories,
            workouts,
            sicknesses,
            decisions,
            routineCheckins,
            WeeklyCaloriePlanService.caloriesByDate(datedTargets)::get
        );

        return new ReflectionContext(
            selectedDate,
            contextStart,
            detailedStart,
            baselineEnd,
            toProfileData(user, selectedDate, selectedDate, selectedDate, datedTargets),
            new DataSemantics(true),
            reflectionPlan(user, selectedDate),
            recentReflections,
            detailed(statuses, DailyStatus::getStatusDate, detailedStart).stream().map(this::toDailyStatusData).toList(),
            routines.stream().filter(routine -> routine.getCadence() == RoutineCadence.DAILY).map(routine -> toRoutineData(routine, checkins.get(routine), detailedStart)).toList(),
            detailed(weights, weight -> DateTimes.toLocalDate(weight.getMeasuredAt()), detailedStart).stream().map(weight -> toWeightData(user, weight)).toList(),
            detailed(bloodPressures, bloodPressure -> DateTimes.toLocalDate(bloodPressure.getMeasuredAt()), detailedStart).stream().map(this::toBloodPressureData).toList(),
            detailed(moods, Mood::getMoodDate, detailedStart).stream().map(this::toMoodData).toList(),
            detailed(sleeps, Sleep::getSleepDate, detailedStart).stream().map(this::toSleepData).toList(),
            detailed(calories, CalorieService.DailyCalories::date, detailedStart).stream().map(this::toCalorieData).toList(),
            toWorkoutContextData(detailed(workouts, Workout::getWorkoutDate, detailedStart)),
            detailed(sicknesses, Sickness::getSicknessDate, detailedStart).stream().map(this::toSicknessData).toList(),
            detailed(decisions, DecisionOutcome::getOutcomeDate, detailedStart).stream().map(this::toDecisionData).toList(),
            toDecisionSummary(decisionOutcomeService.summarize(user, selectedDate)),
            toWeekProgress(weeklyMetricsCalculator.progress(user, selectedDate, weeklyMetricsInput)),
            weeklyMetricsCalculator.baselineWeeks(user, contextStart, baselineEnd, weeklyMetricsInput).stream()
                .map(this::toWeeklySummary)
                .toList(),
            routines.stream().filter(routine -> routine.getCadence() == RoutineCadence.WEEKLY).map(routine -> toCoachRoutineData(routine, detailedStart, selectedDate).evidence()).toList()
        );
    }

    CoachingPlanData reflectionPlan(User user, LocalDate selectedDate) {
        return coachingPlanRepository.findByUser(user)
            .filter(plan -> !plan.getStartDate().isAfter(selectedDate))
            .map(this::toCoachingPlanData).orElse(null);
    }

    private CoachingPlanData toCoachingPlanData(CoachingPlan plan) {
        return new CoachingPlanData(
            plan.getGoal(),
            plan.getPrinciples(),
            plan.getPriorities(),
            plan.getActions(),
            plan.getStartDate(),
            plan.getReviewDate(),
            plan.getNotes(),
            plan.getUpdatedAt()
        );
    }

    private <T> List<T> detailed(List<T> values, Function<T, LocalDate> date, LocalDate detailedStart) {
        return values.stream().filter(value -> !date.apply(value).isBefore(detailedStart)).toList();
    }

    private WeekProgress toWeekProgress(WeeklyMetrics.Progress progress) {
        return new WeekProgress(
            progress.completeWeek(),
            toWeeklySummary(progress.currentPeriod()),
            toWeeklySummary(progress.previousComparablePeriod()),
            toWeeklySummary(progress.yearAgoComparablePeriod())
        );
    }

    private WeeklySummary toWeeklySummary(WeeklyMetrics.Summary summary) {
        return new WeeklySummary(
            summary.startDate(),
            summary.endDate(),
            toAverageStatus(summary.dashboard()),
            summary.routineCheckins(),
            toAverageWeight(summary.weight()),
            toAverageBloodPressure(summary.bloodPressure()),
            summary.moodAverage(),
            toAverageSleep(summary.sleep()),
            toCalorieSummary(summary.calories()),
            toWorkoutSummary(summary.workouts()),
            summary.sicknessesByType(),
            summary.sicknessesBySeverity(),
            new DecisionMetricsData(summary.decisions().wins(), summary.decisions().misses(), summary.decisions().winRate())
        );
    }

    private AverageStatus toAverageStatus(WeeklyMetrics.AverageStatus status) {
        return status == null ? null : new AverageStatus(
            status.routinesPercentage(),
            status.weightPercentage(),
            status.bloodPressurePercentage(),
            status.flexibilityPercentage(),
            status.mindPercentage()
        );
    }

    private AverageWeight toAverageWeight(WeeklyMetrics.AverageWeight weight) {
        return weight == null ? null : new AverageWeight(weight.weightKg(), weight.fatPercentage(), weight.musclePercentage());
    }

    private AverageBloodPressure toAverageBloodPressure(WeeklyMetrics.AverageBloodPressure bloodPressure) {
        return bloodPressure == null ? null : new AverageBloodPressure(bloodPressure.systolic(), bloodPressure.diastolic());
    }

    private AverageSleep toAverageSleep(WeeklyMetrics.AverageSleep sleep) {
        return sleep == null ? null : new AverageSleep(
            sleep.totalSleepSeconds(),
            sleep.deepSleepSeconds(),
            sleep.remSleepSeconds(),
            sleep.lightSleepSeconds(),
            sleep.awakeSeconds(),
            sleep.averageHeartRate(),
            sleep.averageHrv()
        );
    }

    private CalorieSummary toCalorieSummary(WeeklyMetrics.CalorieSummary calories) {
        return new CalorieSummary(
            calories.entryCount(),
            calories.totalCalories(),
            calories.averageCalories(),
            calories.averageTargetCalories(),
            calories.averageDifferenceFromTarget(),
            calories.averageProteinGrams(),
            calories.proteinDayCount(),
            calories.averageCarbohydrateGrams(),
            calories.carbohydrateDayCount(),
            calories.averageFatGrams(),
            calories.fatDayCount()
        );
    }

    private WorkoutSummary toWorkoutSummary(WeeklyMetrics.WorkoutSummary workouts) {
        return new WorkoutSummary(
            workouts.workoutCount(),
            workouts.totalDurationSeconds(),
            workouts.totalDistanceKm(),
            workouts.totalCalories(),
            workouts.strengthVolumeKg()
        );
    }

    private RecentReflectionData toRecentReflectionData(DashboardReflection reflection) {
        return new RecentReflectionData(
            reflection.getReflectionDate(),
            reflection.getTitle(),
            reflection.getSummary(),
            reflection.getPlanProgressScore(),
            reflection.getPlanProgressRationale(),
            reflection.getPositiveSignals(),
            reflection.getWatchouts(),
            reflection.getNextActions(),
            ReflectionSection.from(reflection.getMealsSummary(), reflection.getMealsNextAction()),
            ReflectionSection.from(reflection.getWorkoutsSummary(), reflection.getWorkoutsNextAction())
        );
    }

    private ProfileData toProfileData(User user, LocalDate selectedDate, LocalDate from, LocalDate to,
        List<WeeklyCaloriePlanService.EffectiveCalorieTarget> datedTargets) {
        Integer age = user.getBirthDate() == null ? null : Period.between(user.getBirthDate(), selectedDate).getYears();
        return new ProfileData(
            age,
            user.getHeightCm(),
            user.getSex(),
            user.getFitnessLevel(),
            user.isTakesMedication(),
            user.getWeeklyAverageCalorieMaximum(),
            Map.of(
                "SATURDAY", user.getTypicalCaloriesSaturday(),
                "SUNDAY", user.getTypicalCaloriesSunday(),
                "MONDAY", user.getTypicalCaloriesMonday(),
                "TUESDAY", user.getTypicalCaloriesTuesday(),
                "WEDNESDAY", user.getTypicalCaloriesWednesday(),
                "THURSDAY", user.getTypicalCaloriesThursday(),
                "FRIDAY", user.getTypicalCaloriesFriday()
            ),
            datedTargets.stream().filter(target -> !target.date().isBefore(from))
                .map(target -> new PlannedCalorieTargetData(target.date(), target.calories(), target.weeklyAverageMaximum())).toList(),
            planningPeriods(user, from, to)
        );
    }


    private RoutineData toRoutineData(Routine routine, List<RoutineCheckin> checkins, LocalDate detailedStart) {
        List<LocalDate> detailedCheckinDates = checkins.stream()
            .map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt()))
            .filter(date -> !date.isBefore(detailedStart))
            .toList();
        return new RoutineData(
            routine.getName(),
            DateTimes.toLocalDate(routine.getStartDate()),
            routine.getTypes().stream().map(Enum::name).toList(),
            detailedCheckinDates.size(),
            detailedCheckinDates.isEmpty() ? null : detailedCheckinDates.getLast()
        );
    }

    private DailyStatusData toDailyStatusData(DailyStatus status) {
        return new DailyStatusData(
            status.getStatusDate(),
            status.getRoutinesPercentage(),
            status.getWeightPercentage(),
            status.getBloodPressurePercentage(),
            status.getFlexibilityPercentage(),
            status.getMindPercentage(),
            status.getRoutinesStatus(),
            status.getWeightStatus(),
            status.getBloodPressureStatus(),
            status.getFlexibilityStatus(),
            status.getMindStatus()
        );
    }

    private CoachDtos.CoachDailyStatusData toCoachDailyStatusData(DailyStatus status, LocalDate lastCompletedDate) {
        return new CoachDtos.CoachDailyStatusData(
            status.getStatusDate(),
            lastCompletedDate != null && !status.getStatusDate().isAfter(lastCompletedDate),
            status.getRoutinesPercentage(),
            status.getWeightPercentage(),
            status.getBloodPressurePercentage(),
            status.getFlexibilityPercentage(),
            status.getMindPercentage(),
            status.getRoutinesStatus(),
            status.getWeightStatus(),
            status.getBloodPressureStatus(),
            status.getFlexibilityStatus(),
            status.getMindStatus()
        );
    }

    private WeightData toWeightData(User user, Weight weight) {
        return new WeightData(
            DateTimes.toLocalDate(weight.getMeasuredAt()),
            weight.getWeight(),
            weight.getFatPercentage(),
            weight.getMusclePercentage(),
            weight.getLostWeight(),
            weight.getLostFat(),
            weight.getLostMuscle(),
            toPerformanceWeekData(weightService.getPerformanceWeek(user, weight))
        );
    }

    private CoachDtos.BodyMeasurementData toCoachBodyMeasurementData(User user, Weight weight) {
        return new CoachDtos.BodyMeasurementData(
            DateTimes.toLocalDate(weight.getMeasuredAt()),
            weight.getWeight(),
            weight.getFatPercentage(),
            weight.getFat(),
            weight.getMuscle(),
            weight.getMusclePercentage(),
            weight.getLostWeight(),
            weight.getLostFat(),
            weight.getLostMuscle(),
            toCoachPerformanceWeekData(weightService.getPerformanceWeek(user, weight))
        );
    }

    private PerformanceWeekData toPerformanceWeekData(WeightPerformanceWeek performanceWeek) {
        return performanceWeek == null ? null : new PerformanceWeekData(
            performanceWeek.startDate(), performanceWeek.endDate(), performanceWeek.routineCompletionPercentage()
        );
    }

    private CoachDtos.PerformanceWeekData toCoachPerformanceWeekData(WeightPerformanceWeek performanceWeek) {
        return performanceWeek == null ? null : new CoachDtos.PerformanceWeekData(
            performanceWeek.startDate(), performanceWeek.endDate(), performanceWeek.routineCompletionPercentage()
        );
    }

    private BloodPressureData toBloodPressureData(BloodPressure bloodPressure) {
        return new BloodPressureData(
            DateTimes.toLocalDate(bloodPressure.getMeasuredAt()),
            bloodPressure.getUpper(),
            bloodPressure.getLower(),
            bloodPressure.getLostUpper(),
            bloodPressure.getLostLower()
        );
    }

    private MoodData toMoodData(Mood mood) {
        return new MoodData(mood.getMoodDate(), mood.getPeriod(), mood.getValue(), mood.getNote());
    }

    private SleepData toSleepData(Sleep sleep) {
        return new SleepData(
            sleep.getSleepDate(),
            sleep.getBedtimeStart(),
            sleep.getBedtimeEnd(),
            sleep.getBedtimeStart() == null || sleep.getBedtimeEnd() == null
                ? null
                : ChronoUnit.SECONDS.between(sleep.getBedtimeStart(), sleep.getBedtimeEnd()),
            sleep.getTotalSleepDuration(),
            sleep.getDeepSleepDuration(),
            sleep.getRemSleepDuration(),
            sleep.getLightSleepDuration(),
            sleep.getAwakeTime(),
            sleep.getAverageHeartRate(),
            sleep.getAverageHrv()
        );
    }

    private CalorieData toCalorieData(CalorieService.DailyCalories calorie) {
        return new CalorieData(calorie.date(), calorie.calories());
    }

    private WorkoutContextData toWorkoutContextData(List<Workout> workouts) {
        Map<String, List<WorkoutLine>> linesByExercise = workouts.stream()
            .flatMap(workout -> workout.getLines().stream())
            .filter(line -> line.getExercise().getExerciseType() == ExerciseType.TRAINING)
            .collect(Collectors.groupingBy(line -> line.getExercise().getName(), LinkedHashMap::new, Collectors.toList()));
        return new WorkoutContextData(
            workouts.stream().map(this::toWorkoutData).toList(),
            linesByExercise.entrySet().stream().map(entry -> toWorkoutExerciseData(entry.getKey(), entry.getValue())).toList()
        );
    }

    private WorkoutData toWorkoutData(Workout workout) {
        List<WorkoutLine> trainingLines = workout.getLines().stream().filter(line -> line.getExercise().getExerciseType() == ExerciseType.TRAINING).toList();
        List<WorkoutSegment> segments = trainingLines.stream().flatMap(line -> line.getSegments().stream()).filter(segment -> !segment.isSkipped()).toList();
        return new WorkoutData(
            workout.getWorkoutDate(),
            workout.getNote(),
            trainingLines.stream().map(line -> line.getExercise().getName()).toList(),
            workout.getLines().stream().filter(line -> line.getExercise().getExerciseType() == ExerciseType.WARM_UP).map(line -> line.getExercise().getName()).toList(),
            sumIntegerOrNull(segments.stream().map(WorkoutSegment::getDurationSeconds).toList()),
            sumDecimalOrNull(segments.stream().map(WorkoutSegment::getDistanceKm).toList()),
            sumIntegerOrNull(trainingLines.stream().map(WorkoutLine::getCalories).toList()),
            strengthVolume(segments)
        );
    }

    private CoachDtos.CoachWorkoutData toCoachWorkoutData(Workout workout) {
        List<WorkoutLine> trainingLines = workout.getLines().stream().filter(line -> line.getExercise().getExerciseType() == ExerciseType.TRAINING).toList();
        List<WorkoutSegment> segments = trainingLines.stream().flatMap(line -> line.getSegments().stream()).filter(segment -> !segment.isSkipped()).toList();
        return new CoachDtos.CoachWorkoutData(
            workout.getSessionReference(),
            workout.getWorkoutDate(),
            workout.getNote(),
            workout.getStartTime(), workout.getDurationMinutes(), workout.getWarmUpMinutes(), workout.getTrainingMinutes(), workout.getStretchingMinutes(), workout.getCardioMinutes(),
            workout.getPlannedSessionName(), workout.getPlannedTargets(), workout.isSaunaSession(), workout.getSaunaRoundsMinutes(), workout.getPlannedSaunaRoundsMinutes(),
            trainingLines.stream().map(line -> line.getExercise().getName()).toList(),
            workout.getLines().stream().filter(line -> line.getExercise().getExerciseType() == ExerciseType.WARM_UP).map(line -> line.getExercise().getName()).toList(),
            workout.getLines().stream().filter(line -> line.getExercise().getExerciseType() == ExerciseType.STRETCHING).map(line -> line.getExercise().getName()).toList(),
            sumIntegerOrNull(segments.stream().map(WorkoutSegment::getDurationSeconds).toList()),
            sumDecimalOrNull(segments.stream().map(WorkoutSegment::getDistanceKm).toList()),
            sumIntegerOrNull(trainingLines.stream().map(WorkoutLine::getCalories).toList()),
            strengthVolume(segments)
        );
    }

    private WorkoutExerciseData toWorkoutExerciseData(String exercise, List<WorkoutLine> lines) {
        List<WorkoutSegment> segments = lines.stream().flatMap(line -> line.getSegments().stream()).filter(segment -> !segment.isSkipped()).toList();
        return new WorkoutExerciseData(
            exercise,
            lines.getFirst().getExercise().getTrackingMode(),
            lines.getFirst().getExercise().getCardioMetric(),
            lines.size(),
            segments.size(),
            sumIntegerOrNull(segments.stream().map(WorkoutSegment::getRepetitions).toList()),
            sumIntegerOrNull(segments.stream().map(WorkoutSegment::getDurationSeconds).toList()),
            maximumDecimal(segments.stream().map(WorkoutSegment::getWeight).toList()),
            strengthVolume(segments),
            sumDecimalOrNull(segments.stream().map(WorkoutSegment::getDistanceKm).toList()),
            maximumDecimal(segments.stream().map(WorkoutSegment::getSpeedKph).toList()),
            maximumDecimal(segments.stream().map(WorkoutSegment::getCadenceRpm).toList()),
            maximumDecimal(segments.stream().map(WorkoutSegment::getInclinePercent).toList()),
            maximumInteger(segments.stream().map(WorkoutSegment::getResistanceLevel).toList()),
            sumIntegerOrNull(lines.stream().map(WorkoutLine::getCalories).toList()),
            averageInteger(lines.stream().map(WorkoutLine::getAverageHeartRate).toList())
        );
    }

    private BigDecimal strengthVolume(List<WorkoutSegment> segments) {
        List<BigDecimal> volumes = segments.stream()
            .filter(segment -> segment.getWeight() != null && segment.getRepetitions() != null)
            .map(segment -> segment.getWeight().multiply(BigDecimal.valueOf(segment.getRepetitions())))
            .toList();
        return volumes.isEmpty() ? null : sumDecimal(volumes);
    }

    private SicknessData toSicknessData(Sickness sickness) {
        return new SicknessData(sickness.getSicknessDate(), sickness.getType(), sickness.getSeverity(), sickness.getNote());
    }

    private CoachDtos.CoachRoutineData toCoachRoutineData(Routine routine, LocalDate from, LocalDate to) {
        List<LocalDate> checkinDates = routineCheckinRepository
            .findByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThanOrderByCheckedAtAsc(
                routine,
                DateTimes.startOfDay(RoutinePeriods.start(routine.getUser(), routine.getCadence(), from)),
                DateTimes.startOfDay(to.plusDays(1))
            ).stream()
            .map(checkin -> DateTimes.toLocalDate(checkin.getCheckedAt()))
            .toList();
        return new CoachDtos.CoachRoutineData(
            routine.getId(),
            routine.getCadence(),
            routine.getName(),
            DateTimes.toLocalDate(routine.getStartDate()),
            routine.getTypes().stream().map(Enum::name).toList(),
            checkinDates,
            routine.getCadence() == RoutineCadence.WEEKLY ? checkinDates.stream().map(date -> RoutinePeriods.start(routine.getUser(), RoutineCadence.WEEKLY, date)).distinct().sorted().toList() : List.of()
        );
    }

    private CoachDtos.BackPainEpisodeData toBackPainEpisodeData(BackPainEpisode episode, List<BackPainWorkoutSession> workouts) {
        var loggedAt = episode.getCreatedAt();
        boolean backdated = !episode.getEpisodeDate().equals(loggedAt.atZone(DateTimes.USER_ZONE).toLocalDate());
        return new CoachDtos.BackPainEpisodeData(
            episode.getEpisodeDate(),
            episode.getEpisodeTime(),
            episode.getPeriod(),
            episode.getRegion(),
            episode.getSide(),
            episode.getSeverity(),
            episode.getNote(),
            loggedAt,
            backdated,
            workouts.stream().map(session -> session.at(loggedAt, backdated)).toList()
        );
    }

    private DecisionData toDecisionData(DecisionOutcome decision) {
        return new DecisionData(decision.getOutcomeDate(), decision.getOutcome());
    }

    private DecisionSummaryData toDecisionSummary(DecisionOutcomeService.Summary summary) {
        return new DecisionSummaryData(
            toDecisionMetrics(summary.selectedDate()),
            toDecisionMetrics(summary.rolling30Days()),
            toDecisionMetrics(summary.previous30Days()),
            toDecisionMetrics(summary.allTime()),
            summary.winRateChange(),
            summary.currentWinStreak()
        );
    }

    private DecisionMetricsData toDecisionMetrics(DecisionOutcomeService.Metrics metrics) {
        return new DecisionMetricsData(metrics.wins(), metrics.misses(), metrics.winRate());
    }

    private BigDecimal averageDecimal(List<BigDecimal> values) {
        List<BigDecimal> present = values.stream().filter(java.util.Objects::nonNull).toList();
        if (present.isEmpty()) {
            return null;
        }
        return present.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(present.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal averageInteger(List<Integer> values) {
        List<Integer> present = values.stream().filter(java.util.Objects::nonNull).toList();
        if (present.isEmpty()) {
            return null;
        }
        return BigDecimal.valueOf(present.stream().mapToInt(Integer::intValue).sum())
            .divide(BigDecimal.valueOf(present.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal sumDecimal(List<BigDecimal> values) {
        return values.stream().filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumDecimalOrNull(List<BigDecimal> values) {
        List<BigDecimal> present = values.stream().filter(java.util.Objects::nonNull).toList();
        return present.isEmpty() ? null : sumDecimal(present);
    }

    private Integer sumIntegerOrNull(List<Integer> values) {
        List<Integer> present = values.stream().filter(java.util.Objects::nonNull).toList();
        return present.isEmpty() ? null : present.stream().mapToInt(Integer::intValue).sum();
    }

    private BigDecimal maximumDecimal(List<BigDecimal> values) {
        return values.stream().filter(java.util.Objects::nonNull).max(BigDecimal::compareTo).orElse(null);
    }

    private Integer maximumInteger(List<Integer> values) {
        return values.stream().filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(null);
    }
}
