package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.config.AppProperties;
import com.jllado.weightcontrol.api.dto.PersonalRecordDtos.HistoryEventResponse;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.util.DeliveryLanguage;
import com.jllado.weightcontrol.domain.WeeklyReflection;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Component
public class WeeklySummaryMailSender {

    private static final String LOGO_CONTENT_ID = "weight-control-logo";

    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;
    private final WeeklySummaryEmailViewFactory viewFactory;
    private final AppProperties properties;

    public WeeklySummaryMailSender(
        JavaMailSender mailSender,
        SpringTemplateEngine templateEngine,
        WeeklySummaryEmailViewFactory viewFactory,
        AppProperties properties
    ) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.viewFactory = viewFactory;
        this.properties = properties;
    }

    public void send(User user, WeeklyMetrics.Progress progress, WeeklySummaryMeasurements measurements, List<HistoryEventResponse> records) {
        WeeklySummaryEmailView view = viewFactory.create(user, progress, measurements, records, properties.weeklySummary().appUrl());
        send(view, DeliveryLanguage.forLanguage(user.getLanguage()));
    }

    public void send(User user, WeeklySummarySnapshot snapshot, WeeklyReflection reflection) {
        send(user, snapshot, reflection, null);
    }

    public void send(User user, WeeklySummarySnapshot snapshot, WeeklyReflection reflection, LocalDate reviewDue) {
        send(viewFactory.create(user, snapshot, reflection, properties.weeklySummary().appUrl(), reviewDue), DeliveryLanguage.forLanguage(user.getLanguage()));
    }

    private void send(WeeklySummaryEmailView view, DeliveryLanguage copy) {
        Context context = new Context(copy.locale());
        context.setVariable("copy", copy);
        context.setVariable("summary", view);
        String html = templateEngine.process("email/weekly-summary", context);
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.weeklySummary().senderEmail(), "Weight Control");
            helper.setTo(properties.weeklySummary().recipientEmail());
            helper.setSubject(view.subject());
            helper.setText(plainText(view, copy), html);
            helper.addInline(LOGO_CONTENT_ID, new ClassPathResource("email/weight-control-logo.png"), "image/png");
            message.setHeader("X-Mailgun-Track", "no");
            message.setHeader("X-Mailgun-Track-Clicks", "no");
            message.setHeader("X-Mailgun-Track-Opens", "no");
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException("Could not create weekly summary email", e);
        }
        mailSender.send(message);
    }

    private String plainText(WeeklySummaryEmailView view, DeliveryLanguage copy) {
        var summary = view.visualSummary();
        var routines = summary.routines();
        StringBuilder text = new StringBuilder()
            .append(copy.text("Weight Control weekly summary") + "\n")
            .append(view.dateRange()).append("\n")
            .append(copy.text("Changes in parentheses are relative to last week, ")).append(summary.periods().previous()).append(".\n\n")
            .append(copy.text("Routine completion") + ": ").append(routines.value()).append(" ").append(routines.previous().plainText(copy)).append("\n")
            .append(routines.completed()).append(copy.text(" of ")).append(routines.opportunities())
            .append(copy.text(" daily routine opportunities completed") + "\n");
        routines.days().forEach(day -> text.append(day.label()).append(": ").append(day.value()).append(" · "));
        text.append("\n");
        if (routines.watchoutCount() > 0) {
            text.append("\n" + copy.text("Needs attention") + ": ").append(routines.watchoutCount()).append(copy.text(" routines below 60%") + "\n");
            routines.watchouts().forEach(row -> text.append(row.name()).append(": ").append(row.value()).append("\n"));
            text.append(copy.text("See all routine details") + ": ").append(view.appUrl()).append("\n");
        }
        if (!summary.weeklyRoutines().isEmpty()) {
            text.append("\n" + copy.text("Weekly routines · separate from daily completion") + "\n");
            summary.weeklyRoutines().forEach(row -> text.append(row.name()).append(": ").append(row.value())
                .append(" · ").append(row.dates()).append("\n"));
        }
        text.append("\n" + copy.text("Your week at a glance") + "\n").append(summary.goalsLabel()).append("\n\n");
        summary.overview().forEach(card -> {
            text.append(card.label()).append(": ").append(card.value()).append(card.previous().standalone() ? "\n" : " ").append(card.previous().plainText(copy)).append("\n");
            if (card.showStatus()) text.append(card.status().label()).append(" · ");
            text.append(card.detail()).append("\n\n");
        });
        text.append(copy.text("Workout activity") + "\n")
            .append(copy.text("Mixed workouts count in each category; categories do not add up to total sessions.") + "\n\n");
        if (view.workoutReviewDue() != null)
            text.append(copy.text("Workout plan review due ")).append(view.workoutReviewDue()).append(": ").append(view.workoutPlanUrl()).append("\n\n");
        summary.workouts().forEach(row -> text.append(row.label()).append(": ").append(row.current())
            .append(" ").append(row.previousDelta().plainText(copy)).append(workoutAssessment(row.status(), row.target(), copy)).append("\n"));
        view.visualSummary().workoutTargetNotes().forEach(note -> text.append(note).append("\n"));
        text.append("\n" + copy.text("Nutrition · daily averages") + "\n")
            .append(copy.text("Available targets come from saved evidence. ≈ marks estimated values.") + "\n\n");
        summary.nutrition().rows().forEach(row -> {
            text.append(row.label()).append(": ").append(row.current()).append(" ").append(row.previousDelta().plainText(copy));
            if (!row.current().equals(row.status().label())) text.append(" · ").append(row.status().label());
            text.append("\n" + copy.text("Saved target") + ": ").append(row.target()).append(" · ").append(row.coverage()).append("\n\n");
        });
        text.append(summary.nutrition().note()).append("\n")
            .append(copy.text("View prior targets, coverage and 52-week comparisons") + ": ").append(view.appUrl()).append("\n\n");
        if (summary.reflection() != null) {
            text.append(copy.text("Weekly reflection") + ": ").append(summary.reflection().title()).append("\n")
                .append(summary.reflection().summary()).append("\n\n");
        }
        return text.append(copy.text("Open this weekly summary") + ": ").append(view.appUrl()).append("\n\n")
            .append(copy.text("Full evidence and recommendations are in Weight Control.") + "\n")
            .append(copy.text("Missing days are not treated as zero.") + "\n").toString();
    }
    private String workoutAssessment(WeeklySummaryEmailView.Status status, String target, DeliveryLanguage copy) {
        return target.equals(copy.text("Plan unavailable")) ? "" : " · " + status.label() + " · " + copy.text("Target: ") + target;
    }

}
