package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.util.DeliveryLanguage;
import com.jllado.weightcontrol.domain.AccessRole;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.PushDtos.ReleaseNotificationRequest;
import com.jllado.weightcontrol.api.dto.PushDtos.PushSubscriptionRequest;
import com.jllado.weightcontrol.api.dto.PushDtos.ReminderSettingsRequest;
import com.jllado.weightcontrol.api.dto.PushDtos.ReminderSettingsResponse;
import com.jllado.weightcontrol.api.dto.InAppNotificationDtos.PendingNotificationResponse;
import com.jllado.weightcontrol.config.AppProperties;
import com.jllado.weightcontrol.service.GptActionNotificationService.GptActionCompleted;
import com.jllado.weightcontrol.domain.MoodPeriod;
import com.jllado.weightcontrol.domain.InAppNotification;
import com.jllado.weightcontrol.domain.PushSubscription;
import com.jllado.weightcontrol.domain.Routine;
import com.jllado.weightcontrol.domain.RoutineReminder;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.BackPainEpisodeRepository;
import com.jllado.weightcontrol.repository.BloodPressureRepository;
import com.jllado.weightcontrol.repository.MoodRepository;
import com.jllado.weightcontrol.repository.PushSubscriptionRepository;
import com.jllado.weightcontrol.repository.RoutineCheckinRepository;
import com.jllado.weightcontrol.repository.RoutineReminderRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.repository.WeightRepository;
import com.jllado.weightcontrol.util.DateTimes;
import com.jllado.weightcontrol.util.RoutinePeriods;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@Transactional
public class PushNotificationService {

    static final LocalTime WEIGHT_REMINDER_TIME = LocalTime.of(5, 0);
    static final LocalTime BLOOD_PRESSURE_REMINDER_TIME = LocalTime.of(5, 15);
    static final int REMINDER_TTL_SECONDS = 11 * 60 * 60;
    static final int TEST_TTL_SECONDS = 60;
    static final int APP_UPDATE_TTL_SECONDS = 24 * 60 * 60;
    private static final Logger LOG = LoggerFactory.getLogger(PushNotificationService.class);

    private final PushSubscriptionRepository subscriptionRepository;
    private final RoutineReminderRepository routineReminderRepository;
    private final RoutineCheckinRepository checkinRepository;
    private final MoodRepository moodRepository;
    private final BackPainEpisodeRepository backPainEpisodeRepository;
    private final UserRepository userRepository;
    private final InAppNotificationService inAppNotificationService;
    private final PushGateway gateway;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;

    public PushNotificationService(
        PushSubscriptionRepository subscriptionRepository,
        RoutineReminderRepository routineReminderRepository,
        RoutineCheckinRepository checkinRepository,
        MoodRepository moodRepository,
        BackPainEpisodeRepository backPainEpisodeRepository,
        WeightRepository weightRepository,
        BloodPressureRepository bloodPressureRepository,
        UserRepository userRepository,
        InAppNotificationService inAppNotificationService,
        PushGateway gateway,
        ObjectMapper objectMapper,
        AppProperties properties
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.routineReminderRepository = routineReminderRepository;
        this.checkinRepository = checkinRepository;
        this.moodRepository = moodRepository;
        this.backPainEpisodeRepository = backPainEpisodeRepository;
        this.userRepository = userRepository;
        this.inAppNotificationService = inAppNotificationService;
        this.gateway = gateway;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void register(User user, PushSubscriptionRequest request) {
        requireEnabled();
        String endpointHash = endpointHash(request.endpoint());
        PushSubscription subscription = subscriptionRepository.findByEndpointHash(endpointHash).orElseGet(PushSubscription::new);
        subscription.setUser(user);
        subscription.setEndpoint(request.endpoint());
        subscription.setEndpointHash(endpointHash);
        subscription.setP256dh(request.keys().p256dh());
        subscription.setAuth(request.keys().auth());
        subscriptionRepository.save(subscription);
    }

    public void unregister(User user, String endpoint) {
        requireEnabled();
        subscriptionRepository.findByEndpointHash(endpointHash(endpoint))
            .filter(subscription -> subscription.getUser().getId().equals(user.getId()))
            .ifPresent(subscriptionRepository::delete);
    }

    public void sendTest(User user, String endpoint) {
        requireEnabled();
        PushSubscription subscription = requireOwned(user, endpoint);
        int status = gateway.send(subscription, testPayload(DeliveryLanguage.forLanguage(user.getLanguage())), TEST_TTL_SECONDS);
        if (isExpired(status)) {
            subscriptionRepository.delete(subscription);
            throw new BadRequestException("Push subscription is no longer valid");
        }
        if (status >= 300) {
            throw new PushDeliveryException("Push service returned HTTP " + status);
        }
    }

    @TransactionalEventListener
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void sendGptAction(GptActionCompleted event) {
        CoachActionTiming.time("coachWrite", "pushDelivery", () -> {
            if (!properties.push().enabled()) {
                return true;
            }
            String payload = serialize(new PushPayload(event.title(), event.message(), event.actionUrl(), event.key(), null, dismissUrl(event.notificationId()), event.notificationId()));
            boolean successful = true;
            for (PushSubscription subscription : subscriptionRepository.findByUserId(event.userId())) {
                if (!deliverScheduled(subscription, payload, APP_UPDATE_TTL_SECONDS)) {
                    successful = false;
                }
            }
            return successful;
        }, Boolean::booleanValue);
    }

    @TransactionalEventListener
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void sendUrgePause(UrgePauseService.PauseDue event) {
        if (!properties.push().enabled()) return;
        String payload = serialize(new PushPayload(event.title(), event.message(), event.actionUrl(), event.key(), null, dismissUrl(event.notificationId()), event.notificationId()));
        subscriptionRepository.findByUserId(event.userId())
            .forEach(subscription -> deliverScheduled(subscription, payload, REMINDER_TTL_SECONDS));
    }

    public void sendAppUpdate(ReleaseNotificationRequest request) {
        requireEnabled();
        OffsetDateTime availableAt = ZonedDateTime.now(DateTimes.USER_ZONE).toOffsetDateTime();
        Map<Long, List<PushSubscription>> subscriptionsByUser = subscriptionRepository.findByUserAccessRole(AccessRole.OWNER).stream()
            .collect(java.util.stream.Collectors.groupingBy(subscription -> subscription.getUser().getId()));
        userRepository.findByAccessRoleAndAccessRevokedFalse(AccessRole.OWNER).forEach(user -> {
            var notification = inAppNotificationService.recordAppUpdate(user, request.commitSha(), request.featureName(), availableAt);
            String payload = appUpdatePayload(request.featureName(), notification.getId(), DeliveryLanguage.forLanguage(user.getLanguage()));
            subscriptionsByUser.getOrDefault(user.getId(), List.of())
                .forEach(subscription -> deliverScheduled(subscription, payload, APP_UPDATE_TTL_SECONDS));
        });
    }

    public void sendWeeklySummaryReminder(InAppNotification notification) {
        if (!properties.push().enabled()) return;
        PendingNotificationResponse response = PendingNotificationResponse.from(notification, DeliveryLanguage.forLanguage(notification.getUser().getLanguage()));
        String payload = serialize(new PushPayload(response.title(), response.message(), response.actionUrl(),
            "weekly-summary-reminder-" + notification.getId(), null, dismissUrl(notification.getId()), notification.getId()));
        subscriptionRepository.findByUserId(notification.getUser().getId())
            .forEach(subscription -> deliverScheduled(subscription, payload, REMINDER_TTL_SECONDS));
    }

    public ReminderSettingsResponse reminderSettings(User user) {
        return reminderSettingsResponse(user);
    }

    public ReminderSettingsResponse updateReminderSettings(User user, ReminderSettingsRequest request) {
        if (!request.weightTime().truncatedTo(ChronoUnit.MINUTES).equals(user.getWeightReminderTime())
            || !request.bloodPressureTime().truncatedTo(ChronoUnit.MINUTES).equals(user.getBloodPressureReminderTime())
            || (request.weightDay() != null && request.weightDay() != user.getWeightReminderDay())
            || (request.bloodPressureDay() != null && request.bloodPressureDay() != user.getBloodPressureReminderDay())) {
            throw new BadRequestException("Manage weight and blood pressure reminder schedules in Routines");
        }
        LocalTime morning = request.morningTime().truncatedTo(ChronoUnit.MINUTES);
        LocalTime midday = request.middayTime().truncatedTo(ChronoUnit.MINUTES);
        LocalTime evening = request.eveningTime().truncatedTo(ChronoUnit.MINUTES);
        if (!morning.isBefore(midday) || !midday.isBefore(evening)) {
            throw new BadRequestException("Reminder times must be in morning, midday, and evening order");
        }
        user.setMorningCheckInReminderTime(morning);
        user.setMiddayCheckInReminderTime(midday);
        user.setEveningCheckInReminderTime(evening);
        return reminderSettingsResponse(userRepository.save(user));
    }

    @Scheduled(cron = "0 * * * * *", zone = "Europe/Madrid")
    public void sendRoutineReminders() {
        ZonedDateTime now = ZonedDateTime.now(DateTimes.USER_ZONE);
        sendRoutineReminders(now);
    }

    @Scheduled(cron = "0 * * * * *", zone = "Europe/Madrid")
    public void sendDailyCheckInReminders() {
        ZonedDateTime now = ZonedDateTime.now(DateTimes.USER_ZONE);
        sendDailyCheckInReminders(now.toLocalDate(), now.toLocalTime());
    }

    @Scheduled(cron = "0 * * * * *", zone = "Europe/Madrid")
    public void sendRescheduledReminders() {
        if (!properties.push().enabled()) return;
        OffsetDateTime now = ZonedDateTime.now(DateTimes.USER_ZONE).toOffsetDateTime();
        Map<Long, List<PushSubscription>> subscriptionsByUser = enabledSubscriptionsByUser();
        for (InAppNotification notification : inAppNotificationService.findDueRescheduled(now)) {
            PendingNotificationResponse response = PendingNotificationResponse.from(notification, DeliveryLanguage.forLanguage(notification.getUser().getLanguage()));
            String payload = serialize(new PushPayload(response.title(), response.message(), response.actionUrl(),
                "rescheduled-reminder-" + notification.getId(), snoozeUrl(notification), dismissUrl(notification.getId()), notification.getId(), notification.getUser().getLanguage()));
            deliverReminder(subscriptionsByUser.get(notification.getUser().getId()), payload);
            inAppNotificationService.markRescheduledDelivered(notification);
        }
    }

    void sendDailyCheckInReminders(LocalDate date, LocalTime time) {
        LocalTime reminderTime = time.truncatedTo(ChronoUnit.MINUTES);
        OffsetDateTime availableAt = ZonedDateTime.of(date, reminderTime, DateTimes.USER_ZONE).toOffsetDateTime();
        Map<Long, List<PushSubscription>> subscriptionsByUser = enabledSubscriptionsByUser();
        for (User user : userRepository.findByAccessRoleAndAccessRevokedFalse(AccessRole.OWNER)) {
            MoodPeriod period = reminderPeriod(user, reminderTime);
            if (period == null) {
                continue;
            }
            if (!moodRepository.existsByUserAndMoodDateAndPeriod(user, date, period)) {
                var notification = inAppNotificationService.recordMoodReminder(user, period, date, availableAt);
                String moodPayload = moodPayload(period, date, notification.getId(), DeliveryLanguage.forLanguage(user.getLanguage()));
                deliverReminder(subscriptionsByUser.get(user.getId()), moodPayload);
            }
            if (!backPainEpisodeRepository.existsByUserAndEpisodeDateAndPeriod(user, date, period)) {
                var notification = inAppNotificationService.recordBackReminder(user, period, date, availableAt);
                String backPayload = backPayload(period, date, notification.getId(), DeliveryLanguage.forLanguage(user.getLanguage()));
                deliverReminder(subscriptionsByUser.get(user.getId()), backPayload);
            }
        }
    }

    void sendRoutineReminders(LocalDate date, LocalTime time) {
        sendRoutineReminders(ZonedDateTime.of(date, time, DateTimes.USER_ZONE));
    }

    private void sendRoutineReminders(ZonedDateTime now) {
        LocalDate date = now.toLocalDate();
        LocalTime time = now.toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        Map<Long, List<PushSubscription>> subscriptionsByUser = enabledSubscriptionsByUser();
        for (RoutineReminder reminder : routineReminderRepository.findOwnerReminders(time)) {
            if (reminder.getDay() != null && reminder.getDay() != date.getDayOfWeek()) continue;
            clearSnooze(reminder);
            deliverRoutineReminder(reminder, date, now.toOffsetDateTime(), subscriptionsByUser);
        }
        OffsetDateTime startOfDay = DateTimes.startOfDay(date);
        for (RoutineReminder reminder : routineReminderRepository.findSnoozedOwnerReminders(startOfDay, now.toOffsetDateTime())) {
            clearSnooze(reminder);
            deliverRoutineReminder(reminder, date, now.toOffsetDateTime(), subscriptionsByUser);
        }
    }

    private void clearSnooze(RoutineReminder reminder) {
        if (reminder.getReminderSnoozedUntil() != null) {
            reminder.setReminderSnoozedUntil(null);
            routineReminderRepository.save(reminder);
        }
    }

    private void deliverRoutineReminder(
        RoutineReminder reminder,
        LocalDate date,
        OffsetDateTime availableAt,
        Map<Long, List<PushSubscription>> subscriptionsByUser
    ) {
        Routine routine = reminder.getRoutine();
        if (DateTimes.toLocalDate(routine.getStartDate()).isAfter(date) || isCompleted(routine, date)) {
            return;
        }
        var notification = inAppNotificationService.recordRoutineReminder(reminder, date, availableAt);
        String payload = routinePayload(reminder, date, notification.getId());
        deliverReminder(subscriptionsByUser.get(routine.getUser().getId()), payload);
    }

    private boolean isCompleted(Routine routine, LocalDate date) {
        return checkinRepository.existsByRoutineAndCheckedAtGreaterThanEqualAndCheckedAtLessThan(
            routine,
            DateTimes.startOfDay(RoutinePeriods.start(routine.getUser(), routine.getCadence(), date)),
            DateTimes.startOfDay(date.plusDays(1))
        );
    }

    private Map<Long, List<PushSubscription>> enabledSubscriptionsByUser() {
        if (!properties.push().enabled()) {
            return Map.of();
        }
        return subscriptionRepository.findByUserAccessRole(AccessRole.OWNER).stream()
            .collect(java.util.stream.Collectors.groupingBy(
                subscription -> subscription.getUser().getId(),
                LinkedHashMap::new,
                java.util.stream.Collectors.toList()
            ));
    }

    private void deliverReminder(List<PushSubscription> subscriptions, String payload) {
        if (subscriptions != null) {
            subscriptions.forEach(subscription -> deliverScheduled(subscription, payload, REMINDER_TTL_SECONDS));
        }
    }

    private MoodPeriod reminderPeriod(User user, LocalTime time) {
        if (time.equals(user.getMorningCheckInReminderTime())) {
            return MoodPeriod.MORNING;
        }
        if (time.equals(user.getMiddayCheckInReminderTime())) {
            return MoodPeriod.MIDDAY;
        }
        if (time.equals(user.getEveningCheckInReminderTime())) {
            return MoodPeriod.EVENING;
        }
        return null;
    }

    private boolean deliverScheduled(PushSubscription subscription, String payload, int ttlSeconds) {
        try {
            int status = gateway.send(subscription, payload, ttlSeconds);
            if (isExpired(status)) {
                subscriptionRepository.delete(subscription);
                return false;
            } else if (status >= 300) {
                LOG.warn("Push service returned HTTP {} for subscription {}", status, subscription.getId());
                return false;
            }
            return true;
        } catch (PushDeliveryException e) {
            LOG.error("Failed to deliver push notification for subscription {}", subscription.getId(), e);
            return false;
        }
    }

    private String routinePayload(RoutineReminder reminder, LocalDate date, Long notificationId) {
        Routine routine = reminder.getRoutine();
        String url = "/?routineReminderId=" + routine.getId() + "&routineReminderDate=" + date;
        url += "&routineReminderScheduleId=" + reminder.getId() + "&notificationId=" + notificationId;
        String snoozeUrl = "/api/routines/" + routine.getId() + "/reminders/" + reminder.getId() + "/snooze";
        return serialize(new PushPayload(DeliveryLanguage.forLanguage(routine.getUser().getLanguage()).text("Routine reminder"), routine.getName(), url, "routine-reminder-" + routine.getId(), snoozeUrl, dismissUrl(notificationId), notificationId, routine.getUser().getLanguage()));
    }

    private String moodPayload(MoodPeriod period, LocalDate date, Long notificationId, DeliveryLanguage copy) {
        String label = periodLabel(period);
        String url = "/?checkInReminder=mood&checkInPeriod=" + period + "&checkInReminderDate=" + date + "&notificationId=" + notificationId;
        return serialize(new PushPayload(copy.text(label + " mood reminder"), copy.text("Record your " + label.toLowerCase(java.util.Locale.ROOT) + " mood."), url, "mood-reminder-" + period, snoozeUrl(notificationId), dismissUrl(notificationId), notificationId, copy.code()));
    }

    private String backPayload(MoodPeriod period, LocalDate date, Long notificationId, DeliveryLanguage copy) {
        String label = periodLabel(period);
        String url = "/?checkInReminder=back&checkInPeriod=" + period + "&checkInReminderDate=" + date + "&notificationId=" + notificationId;
        return serialize(new PushPayload(copy.text(label + " back reminder"), copy.text("Record how your back feels, including no pain."), url, "back-reminder-" + period, snoozeUrl(notificationId), dismissUrl(notificationId), notificationId, copy.code()));
    }

    private String snoozeUrl(Long notificationId) {
        return "/api/notifications/" + notificationId + "/snooze";
    }

    private String snoozeUrl(InAppNotification notification) {
        return switch (notification.getType()) {
            case ROUTINE -> "/api/routines/" + notification.getRoutineReminder().getRoutine().getId()
                + "/reminders/" + notification.getRoutineReminder().getId() + "/snooze";
            case MEDICATION -> "/api/medications/doses/" + notification.getMedicationDose().getId() + "/snooze";
            case MOOD, BACK, WEIGHT, BLOOD_PRESSURE -> snoozeUrl(notification.getId());
            default -> null;
        };
    }

    private String periodLabel(MoodPeriod period) {
        return switch (period) {
            case MORNING -> "Morning";
            case MIDDAY -> "Midday";
            case EVENING -> "Evening";
        };
    }

    private String testPayload(DeliveryLanguage copy) {
        return serialize(new PushPayload(copy.text("Notification test"), copy.text("Notifications are working."), "/", "routine-reminder-test", null, null, null));
    }

    private String appUpdatePayload(String featureName, Long notificationId, DeliveryLanguage copy) {
        return serialize(new PushPayload(
            copy.text("Weight Control update available"),
            featureName,
            "/",
            "weight-control-update",
            null,
            dismissUrl(notificationId),
            notificationId
        ));
    }

    private ReminderSettingsResponse reminderSettingsResponse(User user) {
        return new ReminderSettingsResponse(
            user.getMorningCheckInReminderTime(),
            user.getMiddayCheckInReminderTime(),
            user.getEveningCheckInReminderTime(),
            user.getWeightReminderTime(),
            user.getBloodPressureReminderTime(),
            user.getWeightReminderDay(),
            user.getBloodPressureReminderDay(),
            DateTimes.USER_ZONE.getId()
        );
    }

    private String serialize(PushPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not create push notification payload", e);
        }
    }

    private PushSubscription requireOwned(User user, String endpoint) {
        return subscriptionRepository.findByEndpointHash(endpointHash(endpoint))
            .filter(subscription -> subscription.getUser().getId().equals(user.getId()))
            .orElseThrow(() -> new NotFoundException("Push subscription not found"));
    }

    private void requireEnabled() {
        if (!properties.push().enabled()) {
            throw new BadRequestException("Push notifications are disabled");
        }
    }

    private boolean isExpired(int status) {
        return status == 404 || status == 410;
    }

    private String endpointHash(String endpoint) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private String dismissUrl(Long notificationId) {
        return "/api/notifications/" + notificationId + "/dismiss";
    }

    private record PushPayload(String title, String body, String url, String tag, String snoozeUrl, String dismissUrl, Long notificationId,
                               @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String language) {
        private PushPayload(String title, String body, String url, String tag, String snoozeUrl, String dismissUrl, Long notificationId) {
            this(title, body, url, tag, snoozeUrl, dismissUrl, notificationId, null);
        }
    }
}
