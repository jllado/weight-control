package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.ChatGptReflectionActionController;
import com.jllado.weightcontrol.api.dto.ReflectionTarget;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.SaveWeeklyReflectionRequest;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionSection;
import com.jllado.weightcontrol.security.CurrentUserService;
import com.jllado.weightcontrol.api.dto.CoachDtos.ReflectionsContext;
import com.jllado.weightcontrol.api.dto.CoachDtos.WarningView;
import com.jllado.weightcontrol.api.dto.CoachDtos.ResolveWarningRequest;
import com.jllado.weightcontrol.api.dto.WeightDtos.WeightRequest;
import com.jllado.weightcontrol.api.dto.RoutineDtos.RoutineRequest;
import com.jllado.weightcontrol.api.dto.RoutineDtos.WeeklyReminderRequest;
import com.jllado.weightcontrol.api.dto.UserProfileDtos.CalorieShortcutsRequest;
import com.jllado.weightcontrol.api.dto.UserProfileDtos.TypicalCaloriesPerDayRequest;
import com.jllado.weightcontrol.api.dto.UserProfileDtos.UserProfileRequest;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.RoutineAutomaticTrigger;
import com.jllado.weightcontrol.util.RoutinePeriods;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.math.BigDecimal;
import com.jllado.weightcontrol.domain.BloodPressure;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.api.dto.CoachDtos.CreateWarningRequest;
import com.jllado.weightcontrol.api.dto.CoachDtos.WarningContent;
import com.jllado.weightcontrol.api.dto.CoachDtos.UpdateWarningRequest;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.*;
import com.jllado.weightcontrol.domain.CoachDomain;
import com.jllado.weightcontrol.domain.CoachWarningStatus;
import com.jllado.weightcontrol.domain.CoachWarningType;
import com.jllado.weightcontrol.domain.DashboardReflection;
import com.jllado.weightcontrol.domain.InAppNotificationType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WarningDirection;
import com.jllado.weightcontrol.repository.DashboardReflectionRepository;
import com.jllado.weightcontrol.repository.InAppNotificationRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.jllado.weightcontrol.util.DateTimes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example", "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long"})
class ReflectionSectionsPersistenceTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection MariaDBContainer<?> database() {
            return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("reflection_sections");
        }
    }

    @Autowired WeeklyReflectionService weeklyReflections;
    @Autowired WeeklySummaryService weeklySummaryService;
    @Autowired com.jllado.weightcontrol.repository.WorkoutRepository workouts;
    @Autowired com.jllado.weightcontrol.repository.SleepRepository sleeps;
    @Autowired com.jllado.weightcontrol.repository.SavedWeeklySummaryRepository weeklySummaries;
    @Autowired com.jllado.weightcontrol.repository.WeeklyReflectionRepository weeklyRecords;
    @Autowired DashboardReflectionService reflections;
    @Autowired DailyStatusSnapshotService snapshots;
    @Autowired HealthDataContextService context;
    @Autowired UserRepository users;
    @Autowired ObjectMapper json;
    @Autowired DashboardReflectionRepository records;
    @Autowired CoachWarningService warnings;
    @Autowired BloodPressureRepository pressures;
    @Autowired WeightService weightService;
    @Autowired WeightReflectionEvidence weightEvidence;
    @Autowired RoutineService routines;
    @Autowired UserProfileService profiles;
    @Autowired DashboardService dashboard;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired GptActionNotificationService actionNotifications;
    @Autowired InAppNotificationRepository notifications;

    @Test
    void previewsDatedMobilityAndSleepWarningThenReadsBackOneAtomicSave() {
        var selected = LocalDate.of(2026, 11, 28);
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = user("reflection-preflight-" + UUID.randomUUID() + "@example.com", selected);
        snapshots.getOrBuild(owner, selected.minusDays(1));
        var workout = new com.jllado.weightcontrol.domain.Workout();
        workout.setUser(owner);
        workout.setWorkoutDate(selected);
        workout.setNote("Mobility session");
        workout.setDurationMinutes(20);
        workouts.saveAndFlush(workout);
        var sleep = new com.jllado.weightcontrol.domain.Sleep();
        sleep.setUser(owner);
        sleep.setSleepDate(selected);
        sleep.setTotalSleepDuration(5 * 3600);
        sleeps.saveAndFlush(sleep);

        var coach = coach(owner);
        var evidence = coach.getDailyContext(selected);
        assertEquals("Mobility session", evidence.at("/workouts/days/0/note").asText());
        assertEquals(18000, evidence.at("/sleeps/0/totalSleepSeconds").asInt());
        assertTrue(evidence.path("existingReflection").isNull());
        assertEquals(0, jdbc.queryForObject("select count(*) from daily_statuses where user_id=? and status_date=?",
            Integer.class, owner.getId(), selected));

        var proposed = new NewWarningReview(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION, today.minusDays(6),
            assessment(today, WarningDirection.UNCHANGED));
        var review = new WarningReviewEnvelope(today, List.of(), List.of(proposed));
        var request = new SaveReflectionRequest("Mobility recorded", "Mobility was recorded during the selected day.", null, null,
            List.of("Completed mobility"), List.of("Short sleep"), List.of("Review recorded sleep"),
            new ReflectionSection("Meal records unavailable.", "Record meals."),
            new ReflectionSection("Recorded a mobility session.", "Keep recording sessions."), review, true);
        ObjectNode draft = json.valueToTree(request);
        draft.remove(List.of("planProgressScore", "planProgressRationale"));
        String body = json.createObjectNode().set("draft", draft).toString();
        for (String field : List.of("title", "summary", "positiveSignals", "watchouts", "nextActions")) {
            ObjectNode invalid = draft.deepCopy();
            if (draft.get(field).isArray()) invalid.putArray(field).add("word ".repeat(16).strip());
            else invalid.put(field, "word ".repeat(field.equals("title") ? 7 : 26).strip());
            assertThrows(BadRequestException.class, () -> coach.reviewContext(selected, ReflectionTarget.DAILY,
                json.createObjectNode().set("draft", invalid).toString()));
        }
        var missingCoverage = draft.deepCopy();
        ((ObjectNode) missingCoverage.at("/warningReview/newWarnings/0/assessment/metricsReview/metrics/0")).remove("coveredDays");
        assertTrue(assertThrows(BadRequestException.class, () -> coach.reviewContext(selected, ReflectionTarget.DAILY,
            json.createObjectNode().set("draft", missingCoverage).toString())).getMessage().contains("coveredDays"));
        var rated = draft.deepCopy().put("planProgressScore", 7).put("planProgressRationale", "A plan was followed.");
        assertThrows(BadRequestException.class, () -> coach.reviewContext(selected, ReflectionTarget.DAILY,
            json.createObjectNode().set("draft", rated).toString()));

        assertEquals(new ReflectionDraftResult(true), coach.reviewContext(selected, ReflectionTarget.DAILY, body));
        draft.remove("confirmed");
        assertEquals(new ReflectionDraftResult(true), coach.reviewContext(selected, ReflectionTarget.DAILY,
            json.createObjectNode().set("draft", draft).toString()));
        assertTrue(warnings.overview(owner).active().isEmpty());
        assertTrue(reflections.find(owner, selected).isEmpty());
        assertTrue(notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.GPT_ACTION).isEmpty());
        var saved = coach.saveDailyReflection(selected, request);
        var read = coach.getDailyContext(selected).path("existingReflection");
        assertEquals(saved.workouts().summary(), read.at("/workouts/summary").asText());
        assertEquals("SLEEP_DISRUPTION", read.at("/warningReview/items/0/type").asText());
        var warningId = read.at("/warningReview/items/0/id").asLong();
        assertEquals(1, warnings.revisions(owner, warningId, 0).items().size());
        var replacement = json.valueToTree(coach.reviewContext(selected, ReflectionTarget.DAILY, "{}"));
        assertEquals("REQUIRED_BEFORE_PROPOSAL", replacement.at("/draftValidation/status").asText());
        assertEquals(read, replacement.path("existingReflection"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> coach.reviewContext(selected, ReflectionTarget.DAILY, body));
        assertEquals(read, coach.getDailyContext(selected).path("existingReflection"));
        assertEquals(1, notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.GPT_ACTION).size());
        assertEquals(1, warnings.revisions(owner, warningId, 0).items().size());
        assertEquals(0, jdbc.queryForObject("select count(*) from daily_statuses where user_id=? and status_date=?",
            Integer.class, owner.getId(), selected));
        snapshots.getOrBuild(owner, selected);
        assertEquals(read, coach.getDailyContext(selected).path("existingReflection"));
        var materialized = (ObjectNode) coach.getDailyContext(selected);
        materialized.putNull("existingReflection");
        assertEquals(evidence, materialized);
    }

    @Test
    void weeklyPreviewAndIndependentReadbackIncludeTheResolvedWarningAfterItLeavesActive() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var end = LocalDate.of(2026, 11, 27);
        var owner = user("weekly-preflight-" + UUID.randomUUID() + "@example.com", end);
        var coach = coach(owner);
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Earlier nights were short.", "Record sleep.", today.minusDays(14), today,
                WarningMetricFixtures.review(today, false))));
        var review = new WarningReviewEnvelope(today, List.of(new ExistingWarningReview(warning.id(), warning.version(),
            assessment(today, WarningDirection.RESOLVED))), List.of());
        var section = new WeeklyReflectionSection("Reviewed the saved records.", "Continue tracking.");
        var request = new SaveWeeklyReflectionRequest(true, "Weekly review", "Reviewed the closed week.",
            section, section, section, section, section, section, List.of("Continue tracking"), review);
        ObjectNode draft = json.valueToTree(request);
        String body = json.createObjectNode().set("draft", draft).toString();
        assertThrows(BadRequestException.class, () -> coach.reviewContext(end, ReflectionTarget.WEEKLY, body));
        weeklySummaryService.createForFriday(owner, end, end.plusDays(1));
        var firstRead = json.valueToTree(coach.reviewContext(end, ReflectionTarget.WEEKLY, "{}"));
        assertEquals("draftValidation", firstRead.fieldNames().next());
        assertEquals("REQUIRED_BEFORE_PROPOSAL", firstRead.at("/draftValidation/status").asText());
        assertTrue(firstRead.get("existingReflection").isNull());
        ObjectNode tooMany = draft.deepCopy();
        tooMany.putArray("nextWeekActions").add("One").add("Two").add("Three").add("Four");
        assertThrows(BadRequestException.class, () -> coach.reviewContext(end, ReflectionTarget.WEEKLY,
            json.createObjectNode().set("draft", tooMany).toString()));
        assertEquals(new ReflectionDraftResult(true), coach.reviewContext(end, ReflectionTarget.WEEKLY, body));
        draft.remove("confirmed");
        assertEquals(new ReflectionDraftResult(true), coach.reviewContext(end, ReflectionTarget.WEEKLY,
            json.createObjectNode().set("draft", draft).toString()));
        assertThrows(BadRequestException.class, () -> coach.saveWeeklyReflection(end, json.treeToValue(draft, SaveWeeklyReflectionRequest.class)));
        assertEquals(0, warnings.overview(owner).active().getFirst().version());
        assertNull(coach.getWeeklyContext(end).existingReflection());
        assertTrue(notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.GPT_ACTION).isEmpty());

        var saved = coach.saveWeeklyReflection(end, request);
        var read = json.valueToTree(coach.reviewContext(end, ReflectionTarget.WEEKLY, "{}"));
        assertEquals("REQUIRED_BEFORE_PROPOSAL", read.at("/draftValidation/status").asText());
        assertFalse(read.at("/draftValidation/instruction").asText().isBlank());
        assertEquals(json.valueToTree(saved.warningReview()), read.at("/existingReflection/warningReview"));
        assertEquals("RESOLVED", read.at("/existingReflection/warningReview/items/0/status").asText());
        assertFalse(json.valueToTree(coach.getWeeklyContext(end)).has("draftValidation"));
        assertTrue(warnings.overview(owner).active().isEmpty());
        assertEquals(2, warnings.revisions(owner, warning.id(), 0).items().size());
        assertEquals(1, notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.GPT_ACTION).size());
    }

    private ChatGptReflectionActionController coach(User owner) {
        var current = org.mockito.Mockito.mock(CurrentUserService.class);
        org.mockito.Mockito.when(current.requireUser()).thenReturn(owner);
        return new ChatGptReflectionActionController(reflections, current, actionNotifications, weeklyReflections, json);
    }

    @Test
    void oneConfirmationSavesBothWarningsAndWeightResolvesOnlyAfterEveryReasonClears() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var selected = today.minusDays(1);
        var owner = trackedWeightUser(today);
        snapshots.getOrBuild(owner, selected);
        pressure(owner, today.minusDays(50), 119);
        pressure(owner, selected, 119);
        pressure(owner, today, 129);
        var weekStart = PlanningWeekService.period(owner, today).start();
        var lastWeighIn = weekStart.minusDays(15);
        weigh(owner, weekStart.minusDays(40), 66);
        weigh(owner, lastWeighIn, 68);

        var active = warnings.read(owner, WarningView.ACTIVE, null, 0);
        var weight = active.weightProposal().newWarning();
        var pressure = active.bloodPressureProposal().newWarning();
        assertEquals(CoachWarningType.WEIGHT_TREND, weight.type());
        assertEquals(2, weight.assessment().metricsReview().metrics().getFirst().value().intValueExact());
        assertTrue(weight.assessment().evidence().contains("68 kg on " + lastWeighIn));
        assertTrue(weight.assessment().evidence().contains(ChronoUnit.DAYS.between(lastWeighIn, today) + " days since"));
        assertTrue(weight.assessment().evidence().contains("Missed 3"));
        assertEquals(weight, warnings.read(owner, WarningView.ACTIVE, null, 0).weightProposal().newWarning());
        var section = new ReflectionSection("Reviewed evidence.", "Continue recording.");
        var both = confirmed(section, new WarningReviewEnvelope(today, List.of(), List.of(pressure, weight)));
        ObjectNode unconfirmed = json.valueToTree(both);
        unconfirmed.remove(List.of("confirmed", "planProgressScore", "planProgressRationale"));
        assertEquals(new ReflectionDraftResult(true), coach(owner).reviewContext(selected, ReflectionTarget.DAILY,
            json.createObjectNode().set("draft", unconfirmed).toString()));
        assertThrows(BadRequestException.class, () -> coach(owner).saveDailyReflection(selected, json.treeToValue(unconfirmed, SaveReflectionRequest.class)));
        var onlyPressure = confirmed(section, new WarningReviewEnvelope(today, List.of(), List.of(pressure)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> reflections.save(owner, selected, onlyPressure));
        assertTrue(warnings.overview(owner).active().isEmpty());
        assertTrue(reflections.find(owner, selected).isEmpty());

        var created = reflections.save(owner, selected, both).getWarningReview().items();
        assertEquals(2, created.size());
        var weightId = created.stream().filter(item -> item.type() == CoachWarningType.WEIGHT_TREND).findFirst().orElseThrow().id();
        assertEquals(weight.assessment().evidence(), warnings.current(owner, weightId).progress().evidence());
        assertNull(warnings.read(owner, WarningView.REVISIONS, weightId, 0).weightProposal());
        var previous = warnings.read(owner, WarningView.ACTIVE, null, 0);
        var oldRequest = confirmed(section, new WarningReviewEnvelope(today,
            List.of(previous.bloodPressureProposal().existingReview(), previous.weightProposal().existingReview()), List.of()));
        ObjectNode draft = json.valueToTree(oldRequest);
        draft.remove(List.of("planProgressScore", "planProgressRationale"));
        String body = json.createObjectNode().set("draft", draft).toString();
        var coach = coach(owner);
        assertEquals(new ReflectionDraftResult(true), coach.reviewContext(selected, ReflectionTarget.DAILY, body));
        weigh(owner, today, 65);
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> coach.reviewContext(selected, ReflectionTarget.DAILY, body)).getStatusCode().value());
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, oldRequest)).getStatusCode().value());
        assertEquals(0, warnings.current(owner, weightId).version());

        var partial = warnings.read(owner, WarningView.ACTIVE, null, 0);
        assertEquals(weightId, partial.weightProposal().existingReview().id());
        assertEquals("REVIEW", partial.weightProposal().action().name());
        assertEquals(1, partial.weightProposal().existingReview().assessment().metricsReview().metrics().getFirst().value().intValueExact());
        var partialRequest = confirmed(section, new WarningReviewEnvelope(today,
            List.of(partial.bloodPressureProposal().existingReview(), partial.weightProposal().existingReview()), List.of()));
        reflections.save(owner, selected, partialRequest);

        weigh(owner, weekStart.minusDays(24), 67);
        weigh(owner, weekStart.minusDays(10), 67);
        var clear = warnings.read(owner, WarningView.ACTIVE, null, 0);
        assertEquals("RESOLVE", clear.weightProposal().action().name());
        assertEquals(weightId, clear.weightProposal().existingReview().id());
        var review = clear.weightProposal().existingReview();
        var oldContent = warnings.current(owner, weightId).content();
        assertThrows(BadRequestException.class, () -> warnings.update(owner, weightId, new UpdateWarningRequest(review.version(), oldContent)));
        assertThrows(BadRequestException.class, () -> warnings.resolve(owner, weightId,
            new ResolveWarningRequest(review.version(), today, "Clear", review.assessment().metricsReview())));
        reflections.save(owner, selected, confirmed(section, new WarningReviewEnvelope(today,
            List.of(clear.bloodPressureProposal().existingReview(), review), List.of())));
        assertEquals(CoachWarningStatus.RESOLVED, warnings.current(owner, weightId).status());
        assertNull(warnings.read(owner, WarningView.ACTIVE, null, 0).weightProposal());
        assertEquals(1, warnings.overview(owner).active().size());
    }

    @Test
    void neverMeasuredOwnerHasOneProvableMissedWeeksReasonAndNoInventedWeight() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = trackedWeightUser(today);
        var first = warnings.read(owner, WarningView.ACTIVE, null, 0).weightProposal().newWarning();
        var assessment = first.assessment();
        assertTrue(assessment.evidence().contains("No weight measurement recorded through " + today));
        assertTrue(assessment.evidence().contains("Missed 4"));
        assertFalse(assessment.evidence().contains(" kg"));
        assertEquals(1, assessment.metricsReview().metrics().getFirst().value().intValueExact());
        snapshots.getOrBuild(owner, today.minusDays(1));
        var result = reflections.save(owner, today.minusDays(1), confirmed(new ReflectionSection("Reviewed.", "Continue."),
            new WarningReviewEnvelope(today, List.of(), List.of(first))));
        assertEquals(com.jllado.weightcontrol.domain.WarningGoalStatus.NOT_MET, result.getWarningReview().items().getFirst().progress().goalStatus());
    }

    @Test
    void anActiveWeightWarningSurvivesLossOfTheOnlySupportingMeasurement() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var selected = today.minusDays(1);
        var owner = user("unknown-weight-" + UUID.randomUUID() + "@example.com", selected);
        routines.initializeMeasurementRoutines(owner);
        snapshots.getOrBuild(owner, selected);
        var measurement = weigh(owner, today.minusDays(15), 68);
        var first = warnings.read(owner, WarningView.ACTIVE, null, 0).weightProposal().newWarning();
        var section = new ReflectionSection("Reviewed.", "Continue recording.");
        var saved = reflections.save(owner, selected, confirmed(section, new WarningReviewEnvelope(today, List.of(), List.of(first))));
        var weightId = saved.getWarningReview().items().getFirst().id();
        weightService.delete(owner, measurement.getId());
        var pending = warnings.read(owner, WarningView.ACTIVE, null, 0).weightProposal();
        assertEquals("REVIEW", pending.action().name());
        assertEquals(weightId, pending.existingReview().id());
        assertNull(pending.existingReview().assessment().metricsReview().metrics().getFirst().value());
        var reviewed = reflections.save(owner, selected, confirmed(section,
            new WarningReviewEnvelope(today, List.of(pending.existingReview()), List.of())));
        var item = reviewed.getWarningReview().items().getFirst();
        assertEquals(CoachWarningStatus.ACTIVE, item.status());
        assertEquals(WarningDirection.INSUFFICIENT_EVIDENCE, item.progress().direction());
    }

    @Test
    void weightWarningAndCheckinsFollowTheDashboardsShortTransitionWeekAfterReminderEdits() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = trackedWeightUser(today);
        var monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        var profile = new UserProfileRequest(null, 175, null, null, false, 2500,
            new TypicalCaloriesPerDayRequest(2100, 2100, 2100, 2100, 2100, 2100, 2100),
            new CalorieShortcutsRequest(1800, 2100, 2500, 2900), null, DayOfWeek.MONDAY, monday);
        var updated = profiles.update(owner, profile);
        var saturday = monday.minusDays(2);
        var tuesday = monday.plusDays(1);
        weigh(updated, saturday, 70);
        weigh(updated, tuesday, 71);

        var home = dashboard.getDashboard(updated, tuesday);
        assertEquals(saturday, home.weekAgoStatus().saturday().date());
        assertEquals(monday.minusDays(1), home.weekAgoStatus().sunday().date());
        assertNull(home.weekAgoStatus().monday());
        assertEquals(monday, home.weekStatus().monday().date());
        assertEquals(tuesday, home.weekStatus().tuesday().date());

        var routine = weightRoutine(updated);
        var checkins = routines.getCheckins(routine);
        assertEquals(List.of(saturday, tuesday), checkins.stream().map(DateTimes::toLocalDate).toList());
        var completed = RoutinePeriods.completedPeriods(updated, routine.getCadence(), checkins, tuesday);
        assertEquals(List.of(home.weekAgoStatus().saturday().date(), home.weekStatus().monday().date()), completed);
        var before = weightEvidence.assess(updated, tuesday);
        assertEquals(2, before.consecutiveHighWeeks());
        assertEquals(3, before.missedWeeks());
        assertEquals(2, before.reasons().size());

        var notification = new WeeklyReminderRequest(DayOfWeek.THURSDAY, LocalTime.of(18, 15));
        var edited = routines.update(updated, routine.getId(), new RoutineRequest(routine.getName(), routine.getTypes(), null,
            routine.getPersonalRecordsEnabled(), routine.getAutomaticTrigger(), true, routine.getCadence(), List.of(notification)));
        assertEquals(List.of(notification), edited.getReminders().stream()
            .map(reminder -> new WeeklyReminderRequest(reminder.getDay(), reminder.getReminderTime())).toList());
        assertEquals(before, weightEvidence.assess(updated, tuesday));
        routines.update(updated, routine.getId(), new RoutineRequest(routine.getName(), routine.getTypes(), null,
            routine.getPersonalRecordsEnabled(), routine.getAutomaticTrigger(), true, routine.getCadence(), List.of()));
        assertEquals(before, weightEvidence.assess(updated, tuesday));
    }

    @Test
    void accountAgeDoesNotCreateMissesBeforeTheWeightRoutineStarts() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = user("new-weight-routine-" + UUID.randomUUID() + "@example.com", today.minusDays(1));
        var registration = java.sql.Timestamp.from(DateTimes.startOfDay(today.minusDays(60)).toInstant());
        jdbc.update("update users set created_at = ? where id = ?", registration, owner.getId());
        var trackedOwner = users.findById(owner.getId()).orElseThrow();
        assertNull(warnings.read(trackedOwner, WarningView.ACTIVE, null, 0).weightProposal());
        routines.initializeMeasurementRoutines(trackedOwner);
        assertNull(warnings.read(trackedOwner, WarningView.ACTIVE, null, 0).weightProposal());
        var start = PlanningWeekService.period(trackedOwner, today).start();
        assertEquals(1, weightEvidence.assess(trackedOwner, start.plusWeeks(1)).missedWeeks());
        assertEquals(2, weightEvidence.assess(trackedOwner, start.plusWeeks(2)).missedWeeks());
    }

    private User trackedWeightUser(LocalDate today) {
        var owner = user("weight-warning-" + UUID.randomUUID() + "@example.com", today.minusDays(1));
        var trackedSince = java.sql.Timestamp.from(DateTimes.startOfDay(today.minusDays(60)).toInstant());
        jdbc.update("update users set created_at = ? where id = ?", trackedSince, owner.getId());
        var trackedOwner = users.findById(owner.getId()).orElseThrow();
        routines.initializeMeasurementRoutines(trackedOwner);
        jdbc.update("update routines set start_date = ? where id = ?", trackedSince, weightRoutine(trackedOwner).getId());
        return trackedOwner;
    }

    private Routine weightRoutine(User owner) {
        return routines.findAll(owner).stream()
            .filter(routine -> routine.getAutomaticTrigger() == RoutineAutomaticTrigger.WEIGHT_MEASUREMENT).findFirst().orElseThrow();
    }

    private com.jllado.weightcontrol.domain.Weight weigh(User owner, LocalDate date, int kg) {
        return weightService.create(owner, new WeightRequest(DateTimes.startOfDay(date), BigDecimal.valueOf(kg), BigDecimal.valueOf(18), BigDecimal.valueOf(40)));
    }

    @Test
    void confirmedReflectionsFollowTheHomePressureEpisodeWithOtherWarningsAndRejectStaleEvidence() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var selected = today.minusDays(1);
        var owner = user("pressure-reflection-" + UUID.randomUUID() + "@example.com", selected);
        snapshots.getOrBuild(owner, selected);
        pressure(owner, today.minusDays(80), 120);
        pressure(owner, today.minusDays(40), 120);
        var baseline = pressure(owner, today.minusDays(5), 120);
        var elevated = pressure(owner, today, 130);
        var other = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.HEALTH_CHANGE,
            new WarningContent("Existing health change.", "Separate evidence.", "Continue recording.", selected, today,
                WarningMetricFixtures.review(today, false))));
        var otherReview = new ExistingWarningReview(other.id(), other.version(), assessment(today, WarningDirection.UNCHANGED));
        var first = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertEquals("CREATE", first.action().name());
        assertEquals(first, warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal());
        assertEquals(1, warnings.overview(owner).active().size());
        assertTrue(first.newWarning().assessment().evidence().contains("120/75 mmHg (NORMAL)"));
        assertTrue(first.newWarning().assessment().evidence().contains("125/75 mmHg (ELEVATED)"));
        assertNull(warnings.read(owner, WarningView.HISTORY, null, 0).bloodPressureProposal());
        var original = new WarningReviewEnvelope(today, List.of(otherReview), List.of(first.newWarning()));
        var section = new ReflectionSection("Reviewed evidence.", "Continue recording.");
        var missing = new WarningReviewEnvelope(today, List.of(otherReview), List.of());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, confirmed(section, missing)));
        assertThrows(BadRequestException.class, () -> reflections.save(owner, selected, withReview(section, original)));
        assertTrue(reflections.find(owner, selected).isEmpty());

        var high = pressure(owner, today, 160);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, confirmed(section, original)));
        var latest = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertEquals(first.newWarning().requestKey(), latest.newWarning().requestKey());
        assertTrue(latest.newWarning().assessment().evidence().contains("136.67/75 mmHg (HIGH)"));
        var actual = new WarningReviewEnvelope(today, List.of(otherReview), List.of(latest.newWarning()));
        var saved = reflections.save(owner, selected, confirmed(section, actual)).getWarningReview();
        var created = saved.items().stream().filter(item -> item.type() == CoachWarningType.BLOOD_PRESSURE_TREND).findFirst().orElseThrow();
        assertEquals(latest.newWarning().assessment().evidence(), created.progress().evidence());
        assertEquals(WarningDirection.WORSENING, created.progress().direction());
        assertEquals(latest.newWarning().assessment().priorEnd(), created.progress().priorEnd());
        assertEquals(2, saved.items().size());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, confirmed(section, actual)));
        var remaining = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertEquals("REVIEW", remaining.action().name());
        assertEquals(created.id(), remaining.existingReview().id());
        assertEquals(created.version(), remaining.existingReview().version());
        var nextOther = new ExistingWarningReview(other.id(), 1L, otherReview.assessment());
        var next = new WarningReviewEnvelope(today, List.of(nextOther, remaining.existingReview()), List.of());
        reflections.save(owner, selected, confirmed(section, next));
        assertEquals(2, warnings.revisions(owner, created.id(), 0).items().size());
        assertThrows(BadRequestException.class, () -> warnings.update(owner, created.id(),
            new UpdateWarningRequest(1L, other.content())));

        pressures.deleteAll(List.of(high, elevated, baseline));
        var unknown = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertEquals("REVIEW", unknown.action().name());
        assertEquals(WarningDirection.INSUFFICIENT_EVIDENCE, unknown.existingReview().assessment().direction());
        assertNull(unknown.existingReview().assessment().metricsReview().metrics().getFirst().value());
        var reviewed = reflections.save(owner, selected, confirmed(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(other.id(), 2L, otherReview.assessment()), unknown.existingReview()), List.of())));
        assertEquals(CoachWarningStatus.ACTIVE, reviewed.getWarningReview().items().stream()
            .filter(item -> item.id().equals(created.id())).findFirst().orElseThrow().status());

        pressure(owner, today, 115);
        var normal = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertEquals("RESOLVE", normal.action().name());
        assertEquals(created.id(), normal.existingReview().id());
        var resolve = confirmed(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(other.id(), 3L, otherReview.assessment()), normal.existingReview()), List.of()));
        assertThrows(BadRequestException.class, () -> actionNotifications.execute(owner, "Reflection saved", "/reflections", () -> {
            reflections.save(owner, selected, resolve);
            throw new BadRequestException("Later write rejected");
        }));
        assertEquals(2, warnings.current(owner, created.id()).version());
        reflections.save(owner, selected, resolve);
        assertEquals(CoachWarningStatus.RESOLVED, warnings.current(owner, created.id()).status());
        assertNull(warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal());
        assertEquals(other.id(), warnings.overview(owner).active().getFirst().id());
    }

    @Test
    void confirmedNormalAndRaisedTrendsOnTheSameDayCreateSeparateWarningEpisodes() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var selected = today.minusDays(1);
        var owner = user("recurring-pressure-" + UUID.randomUUID() + "@example.com", selected);
        snapshots.getOrBuild(owner, selected);
        pressure(owner, today.minusDays(50), 119);
        pressure(owner, selected, 119);
        pressure(owner, today, 126, 8);
        var section = new ReflectionSection("Reviewed evidence.", "Continue recording.");
        var first = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal().newWarning();
        assertTrue(first.assessment().evidence().contains("122.5/75 mmHg (ELEVATED)"));
        var create = confirmed(section, new WarningReviewEnvelope(today, List.of(), List.of(first)));
        var original = reflections.save(owner, selected, create).getWarningReview().items().getFirst();

        pressure(owner, today, 110, 10);
        var recovered = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal().existingReview();
        assertEquals(original.id(), recovered.id());
        assertTrue(recovered.assessment().evidence().contains("118.33/75 mmHg (NORMAL)"));
        var resolve = confirmed(section, new WarningReviewEnvelope(today, List.of(recovered), List.of()));
        var resolved = reflections.save(owner, selected, resolve).getWarningReview().items().getFirst();
        assertEquals(CoachWarningStatus.RESOLVED, resolved.status());

        pressure(owner, today, 150, 12);
        var recurrence = warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal();
        assertNotNull(recurrence);
        var next = recurrence.newWarning();
        assertNotNull(next);
        assertEquals(first.onsetDate(), next.onsetDate());
        assertNotEquals(first.requestKey(), next.requestKey());
        assertTrue(next.assessment().evidence().contains("118.33/75 mmHg (NORMAL)"));
        assertTrue(next.assessment().evidence().contains("126.25/75 mmHg (ELEVATED)"));
        assertEquals(next, warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal().newWarning());
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, create)).getStatusCode().value());
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, selected, resolve)).getStatusCode().value());
        assertTrue(warnings.overview(owner).active().isEmpty());

        var second = reflections.save(owner, selected, confirmed(section, new WarningReviewEnvelope(today, List.of(), List.of(next))))
            .getWarningReview().items().getFirst();
        assertNotEquals(original.id(), second.id());
        assertEquals(second.id(), warnings.overview(owner).active().getFirst().id());
        assertEquals(original.id(), warnings.history(owner, 0).items().getFirst().id());
        assertEquals(second.id(), warnings.read(owner, WarningView.ACTIVE, null, 0).bloodPressureProposal().existingReview().id());
        assertEquals(2, warnings.revisions(owner, original.id(), 0).items().size());
        assertEquals(1, warnings.revisions(owner, second.id(), 0).items().size());
    }

    @Test
    void concurrentConfirmedWeeklyProposalsCreateBothWarningsAndOneReflection() throws Exception {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = user("weekly-pressure-" + UUID.randomUUID() + "@example.com", today.minusDays(1));
        routines.initializeMeasurementRoutines(owner);
        pressure(owner, today.minusDays(55), 115);
        pressure(owner, today.minusDays(5), 115);
        pressure(owner, today, 150);
        weigh(owner, today.minusDays(15), 68);
        var proposals = warnings.read(owner, WarningView.ACTIVE, null, 0);
        var pressure = proposals.bloodPressureProposal().newWarning();
        var weight = proposals.weightProposal().newWarning();
        var summary = new com.jllado.weightcontrol.domain.SavedWeeklySummary();
        summary.setUser(owner);
        summary.setFridayDate(today.with(java.time.temporal.TemporalAdjusters.previous(java.time.DayOfWeek.FRIDAY)));
        summary.setCreatedAt(Instant.now());
        summary.setSnapshotJson("{}");
        weeklySummaries.saveAndFlush(summary);
        var section = new com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionSection("Recorded evidence.", "Keep recording.");
        var request = new com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.SaveWeeklyReflectionRequest(true, "Weekly review",
            "Reviewed records.", section, section, section, section, section, section, List.of("Continue"),
            new WarningReviewEnvelope(today, List.of(), List.of(pressure, weight)));
        var start = new CyclicBarrier(2);
        Callable<Integer> save = () -> {
            start.await(10, TimeUnit.SECONDS);
            try {
                weeklyReflections.save(owner, summary.getFridayDate(), request);
                return 200;
            } catch (org.springframework.web.server.ResponseStatusException conflict) {
                return conflict.getStatusCode().value();
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(save);
            var b = executor.submit(save);
            assertEquals(List.of(200, 409), java.util.stream.Stream.of(a.get(20, TimeUnit.SECONDS),
                b.get(20, TimeUnit.SECONDS)).sorted().toList());
        }
        var active = warnings.overview(owner).active();
        assertEquals(2, active.size());
        var items = weeklyRecords.findByWeeklySummary(summary).orElseThrow().getWarningReview().items();
        assertEquals(active.stream().map(warning -> warning.id()).toList(), items.stream().map(item -> item.id()).toList());
        for (var warning : active) assertEquals(1, warnings.revisions(owner, warning.id(), 0).items().size());
    }

    private BloodPressure pressure(User user, LocalDate date, int systolic) {
        return pressure(user, date, systolic, 12);
    }

    private BloodPressure pressure(User user, LocalDate date, int systolic, int hour) {
        var pressure = new BloodPressure();
        pressure.setUser(user);
        pressure.setMeasuredAt(date.atTime(hour, 0).atZone(DateTimes.USER_ZONE).toOffsetDateTime());
        pressure.setUpper(systolic);
        pressure.setLower(75);
        pressure.setLostUpper(0);
        pressure.setLostLower(0);
        return pressures.saveAndFlush(pressure);
    }

    private SaveReflectionRequest confirmed(ReflectionSection section, WarningReviewEnvelope review) {
        var request = withReview(section, review);
        return new SaveReflectionRequest(request.title(), request.summary(), request.planProgressScore(),
            request.planProgressRationale(), request.positiveSignals(), request.watchouts(), request.nextActions(),
            request.meals(), request.workouts(), review, true);
    }

    @Test
    void weeklyReviewAndWarningResolveCommitTogetherAndRollbackOnLaterFailure() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = user("weekly-warning-" + UUID.randomUUID() + "@example.com", today.minusDays(1));
        var summary = new com.jllado.weightcontrol.domain.SavedWeeklySummary();
        summary.setUser(owner);
        summary.setFridayDate(today.with(java.time.temporal.TemporalAdjusters.previous(java.time.DayOfWeek.FRIDAY)));
        summary.setCreatedAt(Instant.now());
        summary.setSnapshotJson("{}");
        weeklySummaries.saveAndFlush(summary);
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Short nights recorded.", "Record sleep.", today.minusDays(14), today,
                WarningMetricFixtures.review(today, false))));
        var section = new com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionSection("Reviewed records.", "Keep recording.");
        var review = new WarningReviewEnvelope(today, List.of(new ExistingWarningReview(warning.id(), warning.version(),
            assessment(today, WarningDirection.RESOLVED))), List.of());
        var request = new com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.SaveWeeklyReflectionRequest(true,
            "Week review", "Recorded evidence.", section, section, section, section, section, section, List.of("Continue"), review);
        assertThrows(BadRequestException.class, () -> actionNotifications.execute(owner, "Reflection saved", "/weekly-summaries", () -> {
            weeklyReflections.save(owner, summary.getFridayDate(), request);
            throw new BadRequestException("Later write rejected");
        }));
        assertTrue(weeklyRecords.findByWeeklySummary(summary).isEmpty());
        assertEquals(0, warnings.overview(owner).active().getFirst().version());
        assertEquals(1, warnings.revisions(owner, warning.id(), 0).items().size());
        var result = weeklyReflections.save(owner, summary.getFridayDate(), request);
        assertTrue(warnings.overview(owner).active().isEmpty());
        assertEquals(CoachWarningStatus.RESOLVED, result.warningReview().items().getFirst().status());
        assertEquals(warning.createdAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS), result.warningReview().items().getFirst().createdAt());
        assertEquals(result.warningReview(), weeklyRecords.findByWeeklySummary(summary).orElseThrow().getWarningReview());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> weeklyReflections.save(owner, summary.getFridayDate(), request));
        assertEquals(result.warningReview(), weeklyRecords.findByWeeklySummary(summary).orElseThrow().getWarningReview());
    }

    @Test
    void laterWriteFailureRollsBackEarlierReviewAndProducesNoNotification() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var date = today.minusDays(1);
        var owner = user("atomic-warning-review-" + UUID.randomUUID() + "@example.com", date);
        snapshots.getOrBuild(owner, date);
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Earlier nights were short.", "Record sleep.", today.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var assessment = assessment(today, WarningDirection.IMPROVING);
        var review = new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment)), List.of());
        var section = new ReflectionSection("Recorded evidence is mixed.", "Continue recording.");

        assertThrows(BadRequestException.class, () -> actionNotifications.execute(owner, "Reflection saved", "/reflections", () -> {
            reflections.save(owner, date, withReview(section, review));
            throw new BadRequestException("Later write rejected");
        }));

        assertTrue(reflections.find(owner, date).isEmpty());
        assertEquals(0, warnings.overview(owner).active().getFirst().version());
        assertEquals(1, warnings.revisions(owner, warning.id(), 0).items().size());
        assertTrue(notifications.findPending(owner, today, OffsetDateTime.now(DateTimes.USER_ZONE), Set.of(InAppNotificationType.GPT_ACTION)).isEmpty());
    }

    @Test
    void activeWarningSetAndVersionsMustMatchUnderOwnerLock() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var date = today.minusDays(1);
        var owner = user("warning-set-owner-" + UUID.randomUUID() + "@example.com", date);
        var other = user("warning-set-other-" + UUID.randomUUID() + "@example.com", date);
        snapshots.getOrBuild(owner, date);
        var section = new ReflectionSection("Recorded evidence is mixed.", "Continue recording.");
        var draftedWhenEmpty = new WarningReviewEnvelope(today, List.of(), List.of());
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Earlier nights were short.", "Record sleep.", today.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var otherWarning = warnings.create(other, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.RECOVERY_STRAIN,
            new WarningContent("Recovery varies.", "Earlier recovery was lower.", "Record recovery.", today.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var assessment = assessment(today, WarningDirection.IMPROVING);

        var changedSet = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, date, withReview(section, draftedWhenEmpty)));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, changedSet.getStatusCode());
        var stale = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, date, withReview(section, new WarningReviewEnvelope(today,
                List.of(new ExistingWarningReview(warning.id(), warning.version() + 1, assessment)), List.of()))));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, stale.getStatusCode());
        assertThrows(NotFoundException.class, () -> reflections.save(owner, date, withReview(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(otherWarning.id(), otherWarning.version(), assessment)), List.of()))));
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date, withReview(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment),
                new ExistingWarningReview(warning.id(), warning.version(), assessment)), List.of()))));
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date, withReview(section, new WarningReviewEnvelope(today.minusDays(1),
            List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment)), List.of()))));
        var duplicateType = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> reflections.save(owner, date, withReview(section, new WarningReviewEnvelope(today,
                List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment)),
                List.of(new NewWarningReview(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION, today.minusDays(3), assessment))))));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, duplicateType.getStatusCode());
        assertTrue(reflections.find(owner, date).isEmpty());
        assertEquals(0, warnings.overview(owner).active().getFirst().version());
    }

    @Test
    void exactRetryAfterCreatingWarningRequiresReadBackAndNewConfirmation() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var date = today.minusDays(1);
        var owner = user("warning-retry-" + UUID.randomUUID() + "@example.com", date);
        snapshots.getOrBuild(owner, date);
        var section = new ReflectionSection("Recorded evidence is mixed.", "Continue recording.");
        var initial = assessment(today, WarningDirection.INSUFFICIENT_EVIDENCE);
        initial = new WarningAssessment(initial.direction(), initial.assessment(), initial.evidence(), initial.nextAction(),
            initial.resolutionCriteria(), initial.criteriaProgress(), initial.recentStart(), initial.recentEnd(), null, null, null, null, com.jllado.weightcontrol.service.WarningMetricFixtures.review(initial.recentEnd(), initial.direction()));
        var review = new WarningReviewEnvelope(today, List.of(),
            List.of(new NewWarningReview(UUID.randomUUID(), CoachWarningType.RECOVERY_STRAIN, today.minusDays(3), initial)));
        var request = withReview(section, review);
        reflections.save(owner, date, request);
        var first = ReflectionResponse.from(reflections.find(owner, date).orElseThrow());

        var retry = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> reflections.save(owner, date, request));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, retry.getStatusCode());
        assertEquals(first, ReflectionResponse.from(reflections.find(owner, date).orElseThrow()));
        assertEquals(1, warnings.overview(owner).active().size());
        assertEquals(1, warnings.revisions(owner, first.warningReview().items().getFirst().id(), 0).items().size());
    }

    @Test
    void goalStatusOverridesQualitativeDirectionAndResolutionStaysInHistory() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var owner = user("warning-directions-" + UUID.randomUUID() + "@example.com", today.minusDays(1));
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Earlier nights were short.", "Record sleep.", today.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var section = new ReflectionSection("Historical evidence was reviewed.", "Continue recording.");
        var directions = List.of(WarningDirection.UNCHANGED, WarningDirection.WORSENING,
            WarningDirection.INSUFFICIENT_EVIDENCE, WarningDirection.RESOLVED);
        for (int index = 0; index < directions.size(); index++) {
            var selectedDate = today.minusDays(directions.size() - index);
            snapshots.getOrBuild(owner, selectedDate);
            var current = warnings.overview(owner).active().getFirst();
            var direction = directions.get(index);
            var base = assessment(today, direction);
            var assessment = new WarningAssessment(direction, base.assessment(), base.evidence(), base.nextAction(),
                base.resolutionCriteria(), base.criteriaProgress(), base.recentStart(), base.recentEnd(),
                direction == WarningDirection.INSUFFICIENT_EVIDENCE ? null : base.priorStart(),
                direction == WarningDirection.INSUFFICIENT_EVIDENCE ? null : base.priorEnd(), null,
                direction == WarningDirection.RESOLVED ? "Recent recorded nights support resolution against the stated criteria." : null, com.jllado.weightcontrol.service.WarningMetricFixtures.review(base.recentEnd(), direction));
            reflections.save(owner, selectedDate, withReview(section, new WarningReviewEnvelope(today,
                List.of(new ExistingWarningReview(current.id(), current.version(), assessment)), List.of())));
            var item = ReflectionResponse.from(reflections.find(owner, selectedDate).orElseThrow()).warningReview().items().getFirst();
            assertEquals(direction == WarningDirection.WORSENING ? WarningDirection.UNCHANGED : direction, item.progress().direction());
            assertEquals(direction == WarningDirection.RESOLVED ? CoachWarningStatus.RESOLVED : CoachWarningStatus.ACTIVE, item.status());
            assertEquals(today, item.progress().reviewedDate());
        }
        assertTrue(warnings.overview(owner).active().isEmpty());
        assertEquals(WarningDirection.RESOLVED, warnings.history(owner, 0).items().getFirst().progress().direction());
        assertEquals(WarningDirection.UNCHANGED, ReflectionResponse.from(reflections.find(owner, today.minusDays(4)).orElseThrow())
            .warningReview().items().getFirst().progress().direction());
    }

    @Test
    void changedResolutionCriteriaNeedAnExplanationAndReplacementTouchesOnlyItsOwnSnapshot() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var firstDate = today.minusDays(2);
        var replacementDate = today.minusDays(1);
        var owner = user("warning-criteria-" + UUID.randomUUID() + "@example.com", replacementDate);
        snapshots.getOrBuild(owner, firstDate);
        snapshots.getOrBuild(owner, replacementDate);
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep varies.", "Earlier nights were short.", "Record sleep.", today.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var section = new ReflectionSection("Historical evidence was reviewed.", "Continue recording.");
        var original = assessment(today, WarningDirection.IMPROVING);
        reflections.save(owner, firstDate, withReview(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), warning.version(), original)), List.of())));
        var originalSnapshot = ReflectionResponse.from(reflections.find(owner, firstDate).orElseThrow()).warningReview();
        var changed = new WarningAssessment(WarningDirection.UNCHANGED, original.assessment(), original.evidence(), original.nextAction(),
            "With sufficient recent records, both sleep minimums are met without recurring disruption.",
            original.criteriaProgress(), original.recentStart(), original.recentEnd(), original.priorStart(), original.priorEnd(), null, null, changedGoals(original.metricsReview(), null));
        var current = warnings.overview(owner).active().getFirst();
        assertThrows(BadRequestException.class, () -> reflections.save(owner, replacementDate, withReview(section,
            new WarningReviewEnvelope(today, List.of(new ExistingWarningReview(warning.id(), current.version(), changed)), List.of()))));
        assertTrue(reflections.find(owner, replacementDate).isEmpty());
        assertEquals(current.version(), warnings.overview(owner).active().getFirst().version());

        var explained = new WarningAssessment(changed.direction(), changed.assessment(), changed.evidence(), changed.nextAction(),
            changed.resolutionCriteria(), changed.criteriaProgress(), changed.recentStart(), changed.recentEnd(),
            changed.priorStart(), changed.priorEnd(), "The previous wording omitted evidence coverage.", null, changedGoals(original.metricsReview(), "The recorded personal goal changed."));
        reflections.save(owner, replacementDate, withReview(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), current.version(), explained)), List.of())));
        var firstReplacement = ReflectionResponse.from(reflections.find(owner, replacementDate).orElseThrow()).warningReview();
        assertEquals("The previous wording omitted evidence coverage.", firstReplacement.items().getFirst().progress().criteriaChangeReason());

        var next = warnings.overview(owner).active().getFirst();
        reflections.save(owner, replacementDate, withReview(section, new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), next.version(), changed)), List.of())));
        var updatedReplacement = ReflectionResponse.from(reflections.find(owner, replacementDate).orElseThrow()).warningReview();
        assertEquals(firstReplacement.items().getFirst().id(), updatedReplacement.items().getFirst().id());
        assertEquals(firstReplacement.items().getFirst().version() + 1, updatedReplacement.items().getFirst().version());
        assertEquals(originalSnapshot, ReflectionResponse.from(reflections.find(owner, firstDate).orElseThrow()).warningReview());
    }

    @Test
    void newlyDetectedWarningHasInitialProgressAndOnlyReplacementSnapshotChanges() {
        var today = LocalDate.now(DateTimes.USER_ZONE);
        var firstDate = today.minusDays(2);
        var nextDate = today.minusDays(1);
        var owner = user("new-warning-review-" + UUID.randomUUID() + "@example.com", nextDate);
        snapshots.getOrBuild(owner, firstDate);
        snapshots.getOrBuild(owner, nextDate);
        var section = new ReflectionSection("Recorded evidence is mixed.", "Continue recording.");
        var initial = assessment(today, WarningDirection.INSUFFICIENT_EVIDENCE);
        initial = new WarningAssessment(initial.direction(), initial.assessment(), initial.evidence(), initial.nextAction(),
            initial.resolutionCriteria(), initial.criteriaProgress(), initial.recentStart(), initial.recentEnd(), null, null, null, null, com.jllado.weightcontrol.service.WarningMetricFixtures.review(initial.recentEnd(), initial.direction()));
        var requestKey = UUID.randomUUID();
        var create = new WarningReviewEnvelope(today, List.of(),
            List.of(new NewWarningReview(requestKey, CoachWarningType.RECOVERY_STRAIN, today.minusDays(3), initial)));
        reflections.save(owner, firstDate, withReview(section, create));
        var oldSnapshot = ReflectionResponse.from(reflections.find(owner, firstDate).orElseThrow()).warningReview();
        assertEquals(1, oldSnapshot.items().size());
        assertTrue(oldSnapshot.items().getFirst().progress().initialReview());
        assertEquals(WarningDirection.INSUFFICIENT_EVIDENCE, oldSnapshot.items().getFirst().progress().direction());

        var warning = warnings.overview(owner).active().getFirst();
        var reassessment = new WarningReviewEnvelope(today,
            List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment(today, WarningDirection.IMPROVING))), List.of());
        reflections.save(owner, nextDate, withReview(section, reassessment));
        assertEquals(oldSnapshot, ReflectionResponse.from(reflections.find(owner, firstDate).orElseThrow()).warningReview());
        assertFalse(ReflectionResponse.from(reflections.find(owner, nextDate).orElseThrow()).warningReview().items().getFirst().progress().initialReview());
        var latest = warnings.overview(owner).active().getFirst();
        assertEquals(WarningDirection.UNCHANGED, latest.progress().direction());

        warnings.update(owner, warning.id(), new UpdateWarningRequest(latest.version(),
            new WarningContent("Clarified explanation.", "Supplementary evidence.", "Continue observing.", today.minusDays(3), today, com.jllado.weightcontrol.service.WarningMetricFixtures.review(today, false))));
        assertEquals(today, warnings.overview(owner).active().getFirst().progress().reviewedDate());
        assertEquals(WarningDirection.UNCHANGED, warnings.overview(owner).active().getFirst().progress().direction());
        assertEquals(oldSnapshot, ReflectionResponse.from(reflections.find(owner, firstDate).orElseThrow()).warningReview());
    }

    @Test
    void dailySaveReviewsEveryActiveWarningAndKeepsItsDatedSnapshot() {
        var reviewedDate = LocalDate.now(DateTimes.USER_ZONE);
        var selectedDate = reviewedDate.minusDays(1);
        var owner = user("reviewed-reflection-" + UUID.randomUUID() + "@example.com", selectedDate);
        snapshots.getOrBuild(owner, selectedDate);
        var warning = warnings.create(owner, new CreateWarningRequest(UUID.randomUUID(), CoachWarningType.SLEEP_DISRUPTION,
            new WarningContent("Sleep has varied.", "Earlier recorded nights were short.", "Keep recording sleep.", reviewedDate.minusDays(14), LocalDate.now(DateTimes.USER_ZONE), com.jllado.weightcontrol.service.WarningMetricFixtures.review(LocalDate.now(DateTimes.USER_ZONE), false))));
        var assessment = new WarningAssessment(WarningDirection.IMPROVING, "More recent nights meet both personal minimums.",
            "Recent recorded nights improved against the earlier period; one short night remains.", "Keep a consistent sleep window.",
            "With sufficient recent evidence, sleep is consistently at least 7h in bed and 6h asleep without recurring disruption.", "Recent evidence moves toward the criteria; one short night needs context.",
            reviewedDate.minusDays(6), reviewedDate, reviewedDate.minusDays(13), reviewedDate.minusDays(7), null, null, com.jllado.weightcontrol.service.WarningMetricFixtures.review(reviewedDate, WarningDirection.IMPROVING));
        var review = new WarningReviewEnvelope(reviewedDate, List.of(new ExistingWarningReview(warning.id(), warning.version(), assessment)), List.of());
        var section = new ReflectionSection("Recorded evidence is mixed.", "Continue recording.");
        var base = request(section, section);
        var request = new SaveReflectionRequest(base.title(), base.summary(), base.planProgressScore(), base.planProgressRationale(),
            base.positiveSignals(), base.watchouts(), base.nextActions(), base.meals(), base.workouts(), review, null);

        reflections.save(owner, selectedDate, request);

        var saved = ReflectionResponse.from(reflections.find(owner, selectedDate).orElseThrow()).warningReview();
        assertEquals(reviewedDate, saved.reviewedDate());
        assertEquals(1, saved.items().size());
        assertEquals(warning.id(), saved.items().getFirst().id());
        assertEquals(CoachWarningStatus.ACTIVE, saved.items().getFirst().status());
        assertEquals(WarningDirection.UNCHANGED, saved.items().getFirst().progress().direction());
        assertEquals(1, warnings.overview(owner).active().getFirst().version());
        assertEquals(2, warnings.revisions(owner, warning.id(), 0).items().size());
    }

    @Test
    void omittedWarningReviewCannotSaveDailyReflectionEvenWithNoActiveWarnings() {
        var date = LocalDate.of(2026, 8, 21);
        var owner = user("missing-warning-review-" + UUID.randomUUID() + "@example.com", date);
        snapshots.getOrBuild(owner, date);
        var section = new ReflectionSection("No measured change.", "Keep recording evidence.");

        var valid = request(section, section);
        var omitted = new SaveReflectionRequest(valid.title(), valid.summary(), valid.planProgressScore(), valid.planProgressRationale(),
            valid.positiveSignals(), valid.watchouts(), valid.nextActions(), valid.meals(), valid.workouts(), null, null);
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date, omitted));
        assertTrue(reflections.find(owner, date).isEmpty());
    }

    @Test
    void savesReadsReplacesAndRejectsIncompleteWritesWithoutChangingPriorEvidence() throws Exception {
        var date = LocalDate.of(2026, 8, 20);
        var owner = user("reflection-owner@example.com", date.plusDays(1));
        var other = user("reflection-other@example.com", date.plusDays(1));
        snapshots.getOrBuild(owner, date);
        var meals = new ReflectionSection("Macros are partial in the recorded meals.", "Record portions at lunch.");
        var workouts = new ReflectionSection("Two comparable strength sessions were recorded.", "Repeat the planned strength session.");
        var saved = reflections.save(owner, date, request(meals, workouts));
        var read = ReflectionResponse.from(reflections.find(owner, date).orElseThrow());
        assertEquals(meals, read.meals());
        assertEquals(workouts, read.workouts());
        assertEquals(7, read.planProgressScore());
        assertEquals(List.of("Mood improved"), read.positiveSignals());
        assertTrue(reflections.find(other, date).isEmpty());
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date.plusDays(2), request(meals, workouts)));

        var recent = context.getReflectionContext(owner, date.plusDays(1)).recentReflections().getFirst();
        assertEquals(meals, recent.meals());
        assertEquals(workouts, recent.workouts());
        assertTrue(context.getReflectionContext(owner, date).recentReflections().isEmpty());
        var coach = (ReflectionsContext) context.getHealthContext(owner, date, date, Set.of(CoachDomain.REFLECTIONS), OffsetDateTime.now()).data().get(CoachDomain.REFLECTIONS);
        assertEquals(meals, coach.reflections().getFirst().meals());
        assertFalse(json.writeValueAsString(coach).contains(owner.getEmail()));
        assertFalse(json.writeValueAsString(coach).contains("\"id\""));
        var privateContext = (ReflectionsContext) context.getHealthContext(other, date, date, Set.of(CoachDomain.REFLECTIONS), OffsetDateTime.now()).data().get(CoachDomain.REFLECTIONS);
        assertTrue(privateContext.reflections().isEmpty());

        var expandedBase = request(meals, workouts);
        var longAction = "A".repeat(200);
        var expanded = new SaveReflectionRequest(expandedBase.title(), expandedBase.summary(), expandedBase.planProgressScore(),
            expandedBase.planProgressRationale(), expandedBase.positiveSignals(), expandedBase.watchouts(), List.of(longAction), meals, workouts, expandedBase.warningReview(), null);
        assertEquals(saved.getId(), reflections.save(owner, date, expanded).getId());
        assertEquals(List.of(longAction), ReflectionResponse.from(reflections.find(owner, date).orElseThrow()).nextActions());

        var replacement = new ReflectionSection("Portions remain partly recorded.", "Add a portion note.");
        assertEquals(saved.getId(), reflections.save(owner, date, request(replacement, workouts)).getId());
        var prior = json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow()));
        var valid = new ReflectionSection("No evidence recorded.", "Record evidence.");
        for (var invalid : java.util.Arrays.asList(null,
            new ReflectionSection(" ", "Action"), new ReflectionSection("Summary", " "),
            new ReflectionSection(null, "Action"), new ReflectionSection("Summary", null),
            new ReflectionSection("S".repeat(201), "Action"), new ReflectionSection("Summary", "A".repeat(121)))) {
            assertThrows(BadRequestException.class, () -> reflections.save(owner, date, request(invalid, valid)));
            assertThrows(BadRequestException.class, () -> reflections.save(owner, date, request(valid, invalid)));
            assertEquals(prior, json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow())));
        }
        var compact = request(valid, valid);
        var tooLong = new SaveReflectionRequest(compact.title(), compact.summary(), compact.planProgressScore(),
            compact.planProgressRationale(), compact.positiveSignals(), compact.watchouts(), List.of("A".repeat(201)), valid, valid, compact.warningReview(), null);
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date, tooLong));
        assertEquals(prior, json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow())));
        var omitted = json.readValue("""
            {"title":"Legacy client","summary":"Summary","positiveSignals":["Positive"],"watchouts":["Watch"],"nextActions":["Action"]}
            """, SaveReflectionRequest.class);
        assertThrows(BadRequestException.class, () -> reflections.save(owner, date, omitted));
        assertEquals(prior, json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow())));

        // Simulate an existing pre-section record; read contracts remain compatible.
        var legacy = reflections.find(owner, date).orElseThrow();
        legacy.setMealsSummary(null);
        legacy.setMealsNextAction(null);
        legacy.setWorkoutsSummary(null);
        legacy.setWorkoutsNextAction(null);
        records.saveAndFlush(legacy);
        read = ReflectionResponse.from(reflections.find(owner, date).orElseThrow());
        assertNull(read.meals());
        assertNull(read.workouts());
        assertEquals(1, reflections.getOverview(owner).reflections().size());
    }

    @Test
    void expandedRationalesPersistWithOptionalConfirmationAndRejectInvalidWritesAtomically() throws Exception {
        var date = LocalDate.now(DateTimes.USER_ZONE).minusDays(1);
        var owner = user("long-rationale-" + UUID.randomUUID() + "@example.com", date);
        snapshots.getOrBuild(owner, date);
        var section = new ReflectionSection("Recorded evidence.", "Keep recording.");
        var base = request(section, section);
        for (Boolean confirmed : java.util.Arrays.asList(null, true)) {
            for (int length : List.of(120, 121, 500)) {
                var rationale = "R".repeat(length);
                var request = new SaveReflectionRequest(base.title(), base.summary(), 7, rationale,
                    base.positiveSignals(), base.watchouts(), base.nextActions(), section, section, base.warningReview(), confirmed);
                reflections.save(owner, date, request);
                var read = ReflectionResponse.from(reflections.find(owner, date).orElseThrow());
                assertEquals(rationale, read.planProgressRationale());
                assertEquals(7, read.planProgressScore());
                assertEquals(section, read.meals());
            }
        }
        var before = json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow()));
        var notificationCount = notifications.count();
        for (var invalid : List.of(
            new SaveReflectionRequest(base.title(), base.summary(), 7, "R".repeat(501), base.positiveSignals(),
                base.watchouts(), base.nextActions(), section, section, base.warningReview(), true),
            new SaveReflectionRequest(base.title(), base.summary(), 7, "R".repeat(500), base.positiveSignals(),
                base.watchouts(), base.nextActions(), section, section, base.warningReview(), false))) {
            assertThrows(BadRequestException.class, () -> actionNotifications.execute(owner, "Reflection saved", "/reflections",
                () -> reflections.save(owner, date, invalid)));
            assertEquals(before, json.writeValueAsString(ReflectionResponse.from(reflections.find(owner, date).orElseThrow())));
            assertEquals(notificationCount, notifications.count());
        }
    }

    @Test
    void pagedDailyArchiveIsOwnedAndCoachOverviewRetainsAllSummaries() {
        var newest = LocalDate.of(2026, 10, 20);
        var owner = user("paged-reflection-owner@example.com", newest);
        var other = user("paged-reflection-other@example.com", newest);
        for (int index = 0; index < 13; index++) {
            records.save(reflection(owner, newest.minusDays(index), "Owner " + index));
        }
        records.saveAndFlush(reflection(other, newest, "Other account"));

        var firstPage = reflections.getPagedOverview(owner, 0);
        var secondPage = reflections.getPagedOverview(owner, 1);

        assertEquals(13, firstPage.totalElements());
        assertEquals(2, firstPage.totalPages());
        assertEquals(10, firstPage.reflections().size());
        assertEquals(newest, firstPage.reflections().getFirst().reflectionDate());
        assertEquals(3, secondPage.reflections().size());
        assertEquals(newest.minusDays(10), secondPage.reflections().getFirst().reflectionDate());
        assertEquals(newest.minusDays(12), secondPage.reflections().getLast().reflectionDate());
        assertEquals(13, reflections.getOverview(owner).reflections().size());
        var otherPage = reflections.getPagedOverview(other, 0);
        assertEquals(1, otherPage.totalElements());
        assertEquals("Other account", otherPage.reflections().getFirst().title());
    }


    private com.jllado.weightcontrol.domain.WarningMetricReview changedGoals(com.jllado.weightcontrol.domain.WarningMetricReview review, String reason) {
        var old = review.metrics().getFirst();
        var changed = new com.jllado.weightcontrol.domain.WarningMetric(old.key(), old.label(), old.source(), old.aggregation(),
            old.unit(), old.value(), new java.math.BigDecimal("155000"), old.maximum(), old.coveredDays(), old.goalBasis());
        return new com.jllado.weightcontrol.domain.WarningMetricReview(review.windowDays(), review.windowEnd(), review.todayComplete(),
            review.shortStatus(), List.of(changed, review.metrics().get(1)), reason);
    }

    private DashboardReflection reflection(User user, LocalDate date, String title) {
        var reflection = new DashboardReflection();
        reflection.setUser(user);
        reflection.setReflectionDate(date);
        reflection.setWindowStart(date.minusDays(89));
        reflection.setWindowEnd(date);
        reflection.setGeneratedAt(Instant.parse("2026-10-20T08:00:00Z"));
        reflection.setModel("ChatGPT");
        reflection.setTitle(title);
        reflection.setSummary("Recorded summary");
        reflection.setPositiveSignals(List.of("Positive"));
        reflection.setWatchouts(List.of("Watchout"));
        reflection.setNextActions(List.of("Action"));
        return reflection;
    }

    private User user(String email, LocalDate completed) {
        var user = new User();
        user.setEmail(email);
        user.setLastCompletedDashboardDate(completed);
        return users.save(user);
    }

    private SaveReflectionRequest request(ReflectionSection meals, ReflectionSection workouts) {
        return new SaveReflectionRequest("Steady progress", "Review of recorded evidence.", 7, "Agreed actions are progressing.",
            List.of("Mood improved"), List.of("Sleep varies"), List.of("Keep a regular bedtime"), meals, workouts,
            new WarningReviewEnvelope(LocalDate.now(DateTimes.USER_ZONE), List.of(), List.of()), null);
    }

    private SaveReflectionRequest withReview(ReflectionSection section, WarningReviewEnvelope review) {
        var base = request(section, section);
        return new SaveReflectionRequest(base.title(), base.summary(), base.planProgressScore(), base.planProgressRationale(),
            base.positiveSignals(), base.watchouts(), base.nextActions(), base.meals(), base.workouts(), review, null);
    }

    private WarningAssessment assessment(LocalDate today, WarningDirection direction) {
        return new WarningAssessment(direction, "Recent records improved.", "Recent records compared with the earlier period.",
            "Keep recording the relevant signal.", "Sustained records meet the agreed personal minimums.",
            "Evidence moves toward the agreed criteria.", today.minusDays(6), today, today.minusDays(13), today.minusDays(7), null, null, com.jllado.weightcontrol.service.WarningMetricFixtures.review(today, direction));
    }
}
