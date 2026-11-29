package com.jllado.weightcontrol.api.dto;

import com.jllado.weightcontrol.util.DeliveryLanguage;
import com.jllado.weightcontrol.domain.InAppNotification;
import com.jllado.weightcontrol.domain.InAppNotificationType;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.LocalTime;

public final class InAppNotificationDtos {

    private InAppNotificationDtos() {
    }

    public record RescheduleRequest(@NotNull LocalDate date, @NotNull LocalTime time) {
    }

    public record SnoozeRequest(@NotNull Integer minutes) {
    }

    public record SnoozeResponse(OffsetDateTime nextReminderAt) {
    }

    public record PendingNotificationResponse(
        Long id,
        InAppNotificationType type,
        String title,
        String message,
        LocalDate reminderDate,
        OffsetDateTime availableAt,
        String actionUrl
    ) {
        public static PendingNotificationResponse from(InAppNotification notification) {
            return from(notification, DeliveryLanguage.forLanguage(notification.getUser().getLanguage()));
        }

        public static PendingNotificationResponse from(InAppNotification notification, DeliveryLanguage copy) {
            return new PendingNotificationResponse(
                notification.getId(),
                notification.getType(),
                copy.text(notification.getTitle()),
                message(notification, copy),
                notification.getReminderDate(),
                notification.getAvailableAt(),
                actionUrl(notification)
            );
        }

        private static String message(InAppNotification notification, DeliveryLanguage copy) {
            String message = notification.getMessage();
            if (copy == DeliveryLanguage.EN) return message;
            return switch (notification.getType()) {
                case WEEKLY_SUMMARY -> copy.text("Your summary for the week ending {0} is ready to create.")
                    .replace("{0}", notification.getReminderDate().format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", copy.locale())));
                case MOOD, BACK, WEIGHT, BLOOD_PRESSURE, URGE_PAUSE, GPT_ACTION -> copy.text(message);
                case PERSONAL_RECORD -> {
                    int separator = message.indexOf(" — ");
                    yield separator < 0 ? message : copy.text(message.substring(0, separator)) + message.substring(separator);
                }
                case ROUTINE, MEDICATION, APP_UPDATE -> message;
            };
        }

        private static String actionUrl(InAppNotification notification) {
            return switch (notification.getType()) {
                case ROUTINE -> "/?routineReminderId=" + notification.getRoutineReminder().getRoutine().getId()
                    + "&routineReminderScheduleId=" + notification.getRoutineReminder().getId()
                    + "&routineReminderDate=" + notification.getReminderDate()
                    + "&notificationId=" + notification.getId();
                case MEDICATION -> "/?medicationDoseId=" + notification.getMedicationDose().getId()
                    + "&notificationId=" + notification.getId();
                case MOOD -> checkInActionUrl(notification, "mood");
                case BACK -> checkInActionUrl(notification, "back");
                case WEIGHT -> measurementActionUrl(notification, "weight");
                case BLOOD_PRESSURE -> measurementActionUrl(notification, "blood-pressure");
                case PERSONAL_RECORD, GPT_ACTION, URGE_PAUSE -> notification.getActionUrl();
                case WEEKLY_SUMMARY -> "/weekly-summaries?selectedFridayDate=" + notification.getReminderDate()
                    + "&notificationId=" + notification.getId();
                case APP_UPDATE -> "/";
            };
        }

        private static String checkInActionUrl(InAppNotification notification, String type) {
            return "/?checkInReminder=" + type
                + "&checkInPeriod=" + notification.getPeriod()
                + "&checkInReminderDate=" + notification.getReminderDate()
                + "&notificationId=" + notification.getId();
        }

        private static String measurementActionUrl(InAppNotification notification, String type) {
            return "/?measurementReminder=" + type
                + "&measurementReminderDate=" + notification.getReminderDate()
                + "&notificationId=" + notification.getId();
        }
    }
}
