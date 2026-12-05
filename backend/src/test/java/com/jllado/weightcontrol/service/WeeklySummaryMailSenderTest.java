package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jllado.weightcontrol.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.domain.DailyStatus;
import com.jllado.weightcontrol.domain.SavedWeeklySummary;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.domain.WeeklyReflection;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class WeeklySummaryMailSenderTest {

    @Test
    void saltEmailUsesCapturedStrictLimitInBothMimePartsAndKeepsLegacyUnknown() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        var nutrition = (ObjectNode) json.get("nutrition");
        for (String period : List.of("current", "previous", "yearAgo")) {
            var measures = (com.fasterxml.jackson.databind.node.ArrayNode) nutrition.path(period).path("measures");
            measures.add(mapper.valueToTree(new WeeklyNutritionSnapshot.Measure("salt", "Salt", "g",
                new BigDecimal(period.equals("current") ? "5" : "4.99"), 7, 7, 7, 7, 0,
                new BigDecimal("5"), com.jllado.weightcontrol.domain.MacroTargetComparison.STRICT_MAXIMUM, null)));
        }
        var frozen = mapper.treeToValue(json, WeeklySummarySnapshot.class);
        var message = renderWorkoutEmail(frozen);
        for (String body : List.of(htmlContent(message), plainText(message))) {
            assertTrue(body.contains("Salt"));
            assertTrue(body.contains("At or above limit"));
            assertTrue(body.contains("(+0.01 g)"));
            assertTrue(body.contains("Away from goal"));
        }
        String html = htmlContent(message);
        int saltStart = html.indexOf("id=\"nutrient-salt\"");
        String saltRow = html.substring(saltStart, html.indexOf("</tr>", saltStart));
        assertTrue(saltRow.contains("&lt; 5.00 g") && saltRow.contains("color:#c05621"));
        assertTrue(plainText(message).contains("Salt: 5.00 g (+0.01 g) · Away from goal · At or above limit"));
        assertEquals(new BigDecimal("5"), frozen.nutrition().current().measures().getLast().target());
        var legacy = new WeeklySummaryEmailViewFactory().visualSummary(WeeklySummaryEmailFixtures.populated(), null);
        var salt = legacy.nutrition().rows().stream().filter(row -> row.key().equals("salt")).findFirst().orElseThrow();
        assertEquals("No captured nutrient evidence", salt.coverage());
        assertEquals("Target unavailable", salt.target());
    }

    @Test
    void workoutEmailShowsWeeklyChangeBesideTheCurrentValueAndKeepsItsSavedGoal() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        json.set("workoutTargets", mapper.valueToTree(new WeeklyWorkoutTargets(
            new WeeklyWorkoutTargets.Period(List.of(), 5, 3, 3, 4, 0, 5490),
            new WeeklyWorkoutTargets.Period(List.of(), 6, 3, 3, 4, 0, 6000),
            new WeeklyWorkoutTargets.Period(List.of(), 4, 2, 2, 1, 0, 3600))));
        var message = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class));
        String html = htmlContent(message), text = plainText(message);
        for (String label : List.of("Total sessions", "Strength sessions", "Cardio sessions", "Stretching sessions", "Active cardio minutes")) {
            var cells = workoutCells(html, label);
            assertEquals(1, cells.size(), label);
            assertTrue(cells.getFirst().contains("Goal met") && cells.getFirst().contains("#2f855a"), label);
            assertTrue(cells.getFirst().contains("#486277") && cells.getFirst().contains("(+"), label + " neutral weekly change");
        }
        var minutes = workoutCells(html, "Active cardio minutes").getFirst();
        assertTrue(minutes.contains("91.5 min") && minutes.contains("(+1.5 min)") && minutes.contains("≥ 91.50 min"));
        assertTrue(text.contains("Active cardio minutes: 91.5 min (+1.5 min) · Goal met · Target: ≥ 91.50 min"));
        assertFalse(text.contains("Last week: 90 min"));
        assertFalse(html.contains(">Last week</th>") || html.contains(">52 weeks ago</th>"));
        java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-targets.html"), html);
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-targets.txt"), text);
    }

    @Test
    void bothMailPartsKeepOverviewAndNutritionChangesWithTheirCurrentValues() throws Exception {
        var message = renderWorkoutEmail(WeeklySummaryEmailFixtures.populated());
        String html = htmlContent(message), text = plainText(message);
        for (var example : List.of(List.of("57%", "(+7.1 pp)"),
                List.of("120/80 mm Hg", "(No weekly comparison)"), List.of("125.00 g", "(+5.00 g)"))) {
            String value = java.util.regex.Pattern.quote(example.getFirst());
            String change = java.util.regex.Pattern.quote(example.getLast());
            assertTrue(java.util.regex.Pattern.compile(value + "</strong>\\s*<span[^>]*>" + change + "</span>").matcher(html).find(), example.toString());
            assertTrue(text.contains(example.getFirst() + " " + example.getLast()), example.toString());
        }
        assertTrue(text.contains("Average weight: 68.2 kg\n↓ 0.3 kg vs last week's average"));
        assertTrue(text.contains("Routine completion: 57% (+7.1 pp) · Toward goal"));
        assertTrue(text.contains("Follow-up weight: 68.1 kg (No weekly comparison)"));
        for (String body : List.of(html, text)) {
            assertTrue(body.contains("Changes in parentheses are relative to last week"));
            assertTrue(body.contains("View prior targets, coverage and 52-week comparisons"));
            assertTrue(body.contains("Measured 24 October 2026"));
        }
    }

    @Test
    void weeklyWeightShowsTheDatedComparisonInBothMailParts() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated(LocalDate.of(2026, 11, 21)));
        json.put("schemaVersion", 14);
        ((ObjectNode) json.at("/progress/currentPeriod/weight")).put("weightKg", 72).put("fatPercentage", 18.1).put("measurementCount", 1);
        ((ObjectNode) json.at("/progress/previousComparablePeriod")).putNull("weight");
        json.putObject("weeklyWeightHistory").putObject("priorWeight").put("measuredDate", "2026-11-07").put("weightKg", 69.8);
        var snapshot = mapper.treeToValue(json, WeeklySummarySnapshot.class);
        for (String language : List.of("en", "es")) {
            User owner = user();
            owner.setLanguage(language);
            boolean english = language.equals("en");
            String label = english ? "Average weight" : "Peso medio";
            String current = english ? "72.0 kg" : "72,0 kg";
            String expected = english ? "↑ 2.2 kg since Nov 7 (69.8 kg)" : "↑ 2,2 kg desde el 7 nov (69,8 kg)";
            var message = renderEmail(owner, snapshot, null);
            String html = htmlContent(message), plain = plainText(message);
            int start = html.indexOf(">" + label + "</h3>");
            String card = html.substring(start, html.indexOf("</td>", start));
            assertTrue(card.contains(current));
            assertTrue(java.util.regex.Pattern.compile("color:#486277;\\s*display:block;").matcher(card).find(), card);
            assertTrue(card.contains(">" + expected + "</span>"));
            assertTrue(plain.contains(label + ": " + current + "\n" + expected + "\n"));
            assertFalse(card.contains(english ? "last week" : "semana pasada"));
            if (english) {
                java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
                java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-weight-comparison.html"), html);
            }
        }
    }

    @Test
    void workoutEmailKeepsUnknownTargetsAndPartialEvidenceNeutralAndKnownZeroVisible() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        json.set("workoutTargets", mapper.valueToTree(new WeeklyWorkoutTargets(
            new WeeklyWorkoutTargets.Period(List.of(), 5, 3, 3, 4, 0, 6000), null,
            new WeeklyWorkoutTargets.Period(List.of(), 4, 2, 2, 1, 0, 3600))));
        ((ObjectNode) json.at("/progress/currentPeriod/workouts")).put("activeCardioSeconds", 90).put("cardioDurationComplete", false);
        ((ObjectNode) json.at("/progress/yearAgoComparablePeriod/workouts")).put("activeCardioSeconds", 0);
        var message = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class));
        String html = htmlContent(message), text = plainText(message);
        var minutes = workoutCells(html, "Active cardio minutes");
        assertTrue(minutes.get(0).contains("Partial coverage") && minutes.get(0).contains("Not available") && minutes.get(0).contains("#486277"));
        assertTrue(minutes.getFirst().contains("(No weekly comparison)"));
        assertTrue(text.contains("≥ 1.5 min · Partial coverage (No weekly comparison) · Not available · Target: ≥ 100.00 min"));
        assertFalse(text.contains("Last week: 90 min"));
        java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-partial.html"), html);
    }

    @Test
    void archivedUnavailableTargetsDescribeOnlyTheCapturedEvidence() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        var evidence = new com.jllado.weightcontrol.api.dto.WorkoutAssessmentDtos.AssessmentWeeklyPlanData("UNAVAILABLE", null, null, null, null);
        var days = List.of(new WeeklyWorkoutTargets.Day(LocalDate.of(2026, 10, 3), evidence),
            new WeeklyWorkoutTargets.Day(LocalDate.of(2026, 10, 4), evidence));
        var unavailable = new WeeklyWorkoutTargets.Period(days, null, null, null, null, null, null);
        json.set("workoutTargets", mapper.valueToTree(new WeeklyWorkoutTargets(unavailable, null, null)));
        var message = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class));
        for (String body : List.of(plainText(message), htmlContent(message))) {
            assertEquals(1, occurrences(body, "the saved report contains no applicable plan targets"));
        }
    }

    @Test
    void rendersBothPartsAndSubjectInTheAccountLanguageAndPreservesJournalText() throws Exception {
        var owner = user();
        owner.setLanguage("es");
        var transport = mock(JavaMailSender.class);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(transport.createMimeMessage()).thenReturn(message);
        var reflection = weeklyReflection(LocalDate.of(2026, 10, 23));
        reflection.setTitle("Average sleep");
        reflection.setSummary("My original reflection about Average sleep.");
        new WeeklySummaryMailSender(transport, templateEngine(), new WeeklySummaryEmailViewFactory(), properties())
            .send(owner, WeeklySummaryEmailFixtures.populated(), reflection, LocalDate.of(2026, 10, 25));
        message.saveChanges();
        assertTrue(message.getSubject().startsWith("Tu resumen semanal de Weight Control"));
        for (String body : List.of(htmlContent(message), plainText(message))) {
            for (String translated : List.of("Cumplimiento de rutinas", "Sueño medio", "Proteínas", "octubre",
                    "Reflexión semanal", "My original reflection about Average sleep.")) assertTrue(body.contains(translated), translated);
            assertFalse(body.contains("Not available"));
        }
        assertTrue(htmlContent(message).contains("lang=\"es\""));
    }

    private MimeMessage renderWorkoutEmail(WeeklySummarySnapshot snapshot) throws Exception {
        return renderWorkoutEmail(snapshot, null);
    }

    private MimeMessage renderWorkoutEmail(WeeklySummarySnapshot snapshot, LocalDate reviewDue) throws Exception {
        return renderEmail(user(), snapshot, reviewDue);
    }

    private MimeMessage renderEmail(User user, WeeklySummarySnapshot snapshot, LocalDate reviewDue) throws Exception {
        JavaMailSender transport = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(transport.createMimeMessage()).thenReturn(message);
        new WeeklySummaryMailSender(transport, templateEngine(), new WeeklySummaryEmailViewFactory(), properties()).send(user, snapshot, null, reviewDue);
        message.saveChanges();
        return message;
    }

    private static int occurrences(String body, String phrase) {
        return body.split(java.util.regex.Pattern.quote(phrase), -1).length - 1;
    }

    @Test
    void bothMailPartsShowDatedEarlierContextOnceAndKeepTheSavedMoodBand() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        json.put("schemaVersion", 12);
        var outcomes = (ObjectNode) json.get("outcomes");
        outcomes.putNull("weight").putNull("bloodPressure");
        outcomes.putObject("priorWeight").put("measuredDate", "2026-10-20").put("weightKg", 75.6);
        outcomes.putObject("priorBloodPressure").put("measuredDate", "2026-10-18").put("systolic", 112).put("diastolic", 72);
        ((ObjectNode) json.at("/progress/currentPeriod/weight")).put("measurementCount", 1);
        ((ObjectNode) json.at("/progress/currentPeriod")).put("moodAverage", new BigDecimal("3.97"));
        var message = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class), LocalDate.of(2026, 10, 22));
        for (String body : List.of(htmlContent(message), plainText(message))) {
            assertTrue(body.contains("23 October 2026 – 25 October 2026"));
            assertTrue(body.contains("Latest earlier reading: 75.6 kg on 20 October 2026"));
            assertTrue(body.contains("Latest earlier reading: 112/72 mm Hg on 18 October 2026"));
            assertTrue(body.contains("1 reading"));
            assertFalse(body.contains("1 readings"));
            assertTrue(body.contains("3.97/5"));
            assertTrue(body.contains("Neutral"));
            assertEquals(1, occurrences(body, "Workout plan review due 22 October 2026"));
            assertTrue(body.contains("https://weight.example/workouts?tab=plan"));
            String pressure = body.substring(body.indexOf("Follow-up blood pressure"), body.indexOf("112/72 mm Hg"));
            assertEquals(1, occurrences(pressure, "Not available"));
        }
        outcomes.putNull("priorBloodPressure");
        var withoutPrior = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class));
        for (String body : List.of(htmlContent(withoutPrior), plainText(withoutPrior))) {
            assertTrue(body.contains("Latest earlier reading: 75.6 kg on 20 October 2026"));
            assertEquals(1, occurrences(body, "No earlier reading"));
            assertFalse(body.contains("Workout plan review due"));
        }
    }

    @Test
    void omegaAssessmentIdentifiesEachCapturedFormTargetAndMissingEvidenceInBothMailParts() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(WeeklySummaryEmailFixtures.populated());
        var forms = (com.fasterxml.jackson.databind.node.ArrayNode) json.at("/nutrition/current/measures");
        forms.add(mapper.valueToTree(new WeeklyNutritionSnapshot.Measure("epaDha", "EPA+DHA", "mg",
            new BigDecimal("220.0"), 7, 7, 7, 7, 1, new BigDecimal("320"), com.jllado.weightcontrol.domain.MacroTargetComparison.MINIMUM, null)));
        forms.add(mapper.valueToTree(new WeeklyNutritionSnapshot.Measure("ala", "ALA", "mg",
            null, 0, 1, 1, 2, 0, new BigDecimal("1050"), com.jllado.weightcontrol.domain.MacroTargetComparison.MINIMUM, null)));
        var message = renderWorkoutEmail(mapper.treeToValue(json, WeeklySummarySnapshot.class));
        for (String body : List.of(htmlContent(message), plainText(message))) {
            assertTrue(body.contains("EPA+DHA: ≈ 220 mg (target ≥ 320 mg, Below goal)"));
            assertTrue(body.contains("ALA: no complete-day intake average (target ≥ 1050 mg)"));
        }
        String html = htmlContent(message);
        int omegaRow = html.indexOf("id=\"nutrient-omega3\"");
        int details = html.indexOf("<td colspan=\"3\" headers=\"nutrient-omega3\"", omegaRow);
        assertTrue(omegaRow >= 0 && details > omegaRow);
        String values = html.substring(omegaRow, details);
        assertTrue(values.contains("Below goal") && values.contains("(0.00 mg)"));
        assertFalse(values.contains("EPA+DHA:"));
        String formTargets = html.substring(details, html.indexOf("</td>", details));
        assertTrue(formTargets.contains("This week · 17 Oct – 23 October 2026"));
        assertFalse(formTargets.contains("Last week"));
        assertTrue(formTargets.contains("EPA+DHA: ≈ 220 mg"));
        assertEquals(1, occurrences(formTargets, "EPA+DHA:"));
        assertEquals(1, occurrences(formTargets, "ALA:"));
    }

    private List<String> workoutCells(String html, String label) {
        String row = html.substring(html.indexOf(">" + label + "</th>"));
        row = row.substring(0, row.indexOf("</tr>"));
        var matcher = java.util.regex.Pattern.compile("<td\\b[^>]*>(.*?)</td>", java.util.regex.Pattern.DOTALL).matcher(row);
        List<String> cells = new ArrayList<>();
        while (matcher.find()) cells.add(matcher.group(1));
        return cells;
    }

    @Test
    void populatedSavedEmailRendersItsEvidenceAndPreservesTheInlineLogo() throws Exception {
        JavaMailSender transport = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(transport.createMimeMessage()).thenReturn(message);
        var snapshot = WeeklySummaryEmailFixtures.populated();
        new WeeklySummaryMailSender(transport, templateEngine(), new WeeklySummaryEmailViewFactory(), properties())
            .send(user(), snapshot, weeklyReflection(snapshot.fridayDate()));
        message.saveChanges();
        String html = htmlContent(message);
        String text = plainText(message);
        for (String body : List.of(html, text)) {
            assertTrue(!body.contains("Hello, Owner"));
            assertTrue(body.contains("EXCELLENT"));
            assertTrue(body.contains("Weekly routines"));
            assertTrue(body.contains("≈"));
            assertTrue(body.contains("Total omega-3"));
            assertTrue(!body.contains("Delta["));
            assertTrue(!body.contains("Next steps"));
            assertTrue(!body.contains("Body evidence."));
        }
        assertTrue(html.contains("cid:weight-control-logo"));
        java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-visual-summary.html"), html);
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-visual-summary.txt"), text);
        try (var logo = getClass().getResourceAsStream("/email/weight-control-logo.png")) {
            String image = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(logo.readAllBytes());
            java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-visual-summary-preview.html"),
                html.replace("cid:weight-control-logo", image));
        }
    }

    @Test
    void emailKeepsReflectionSummaryAndAppLinkWithoutRecommendationsOrDetailedEvidence() throws Exception {
        JavaMailSender transport = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(transport.createMimeMessage()).thenReturn(message);
        LocalDate friday = LocalDate.of(2026, 8, 14);
        WeeklySummarySnapshot snapshot = new WeeklySummarySnapshot(8, friday.minusDays(6), friday,
            new WeeklyMetricsCalculator().progress(user(), friday, input(friday)),
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(), null, List.of(), List.of());
        new WeeklySummaryMailSender(transport, templateEngine(), new WeeklySummaryEmailViewFactory(), properties())
            .send(user(), snapshot, weeklyReflection(friday));
        message.saveChanges();
        for (String body : List.of(htmlContent(message), plainText(message))) {
            assertTrue(body.contains("Saved evidence."));
            assertTrue(body.contains("https://weight.example/weekly-summaries/2026-08-14"));
            for (String excluded : List.of("Next steps", "Activate in app", "Review body data.", "Body evidence.", "Detailed measurements", "Personal records", "New records")) {
                assertTrue(!body.contains(excluded), excluded);
            }
            assertTrue(body.indexOf("Routine completion") < body.indexOf("Average sleep"));
            assertTrue(body.indexOf("Average sleep") < body.indexOf("Workout activity"));
        }
    }

    @Test
    void sendsMultipartEmailWithHtmlTextLogoAndPrivacyHeaders() throws Exception {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(javaMailSender.createMimeMessage()).thenReturn(message);
        WeeklySummaryMailSender sender = new WeeklySummaryMailSender(
            javaMailSender,
            templateEngine(),
            new WeeklySummaryEmailViewFactory(),
            properties()
        );
        User user = user();
        LocalDate end = LocalDate.of(2026, 8, 14);
        WeeklyMetrics.Progress progress = new WeeklyMetricsCalculator().progress(user, end, input(end));

        sender.send(user, progress, emptyMeasurements(), List.of());
        message.saveChanges();

        verify(javaMailSender).send(message);
        assertEquals("Weight Control", ((InternetAddress) message.getFrom()[0]).getPersonal());
        assertEquals("summary@example.com", ((InternetAddress) message.getAllRecipients()[0]).getAddress());
        assertTrue(message.getSubject().startsWith("Your Weight Control weekly summary"));
        assertArrayEquals(new String[]{"no"}, message.getHeader("X-Mailgun-Track"));
        assertArrayEquals(new String[]{"no"}, message.getHeader("X-Mailgun-Track-Clicks"));
        assertArrayEquals(new String[]{"no"}, message.getHeader("X-Mailgun-Track-Opens"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        message.writeTo(output);
        String raw = output.toString(StandardCharsets.UTF_8);
        assertTrue(raw.contains("multipart/alternative"));
        assertTrue(raw.contains("Content-ID: <weight-control-logo>"));
        assertTrue(raw.contains("Routine completion"));
        assertTrue(!htmlContent(message).contains("No new records this week"));
        assertTrue(plainText(message).contains("+25.0 pp"));
        assertTrue(htmlContent(message).contains("Open this weekly summary"));
        for (String content : List.of("Workout activity", "Strength sessions", "Cardio sessions", "Stretching sessions", "Active cardio minutes", "0 min")) {
            assertTrue(htmlContent(message).contains(content), content);
            assertTrue(plainText(message).contains(content), content);
        }
    }

    @Test
    void savedSummaryEmailIncludesOnlyItsWeeklyReflectionAndDatedMissingOutcomeWarnings() throws Exception {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        MimeMessage withoutReflection = new MimeMessage(Session.getInstance(new Properties()));
        MimeMessage withReflection = new MimeMessage(Session.getInstance(new Properties()));
        when(javaMailSender.createMimeMessage()).thenReturn(withoutReflection, withReflection);
        WeeklySummaryMailSender sender = new WeeklySummaryMailSender(javaMailSender, templateEngine(), new WeeklySummaryEmailViewFactory(), properties());
        User user = user();
        LocalDate friday = LocalDate.of(2026, 8, 14);
        WeeklyMetrics.Progress progress = new WeeklyMetricsCalculator().progress(user, friday, input(friday));
        WeeklySummarySnapshot snapshot = new WeeklySummarySnapshot(
            1, LocalDate.of(2026, 8, 8), friday, progress,
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(),
            new WeeklySummarySnapshot.GoalEvidence(false, null, null, null, "Historical plan unavailable."), List.of(),
            List.of("No weight measurement was recorded Friday, Saturday, or Sunday.", "No blood pressure measurement was recorded Friday, Saturday, or Sunday.")
        );

        sender.send(user, snapshot, null);
        var reflection = weeklyReflection(friday);
        reflection.setId(42L);
        reflection.setNextWeekActions(List.of("Review body data.", " review body DATA. "));
        sender.send(user, snapshot, reflection);
        withoutReflection.saveChanges();
        withReflection.saveChanges();
        String noReflectionHtml = htmlContent(withoutReflection);
        String reflectionHtml = htmlContent(withReflection);
        String reflectionText = plainText(withReflection);

        assertTrue(noReflectionHtml.contains("Not available"));
        assertTrue(noReflectionHtml.contains("weekly-summaries/2026-08-14"));
        assertTrue(!noReflectionHtml.contains("Weekly reflection</h2>"));
        assertTrue(reflectionHtml.contains("Week &lt;review&gt;"));
        assertTrue(reflectionHtml.contains("Saved evidence."));
        assertTrue(reflectionText.contains("Weekly reflection: Week <review>"));
        for (String body : List.of(reflectionHtml, reflectionText)) {
            assertTrue(!body.contains("Review body data."));
            assertTrue(!body.contains("/actions?source="));
            assertTrue(!body.contains("Next steps"));
            assertTrue(!body.contains("Detailed measurements"));
            assertTrue(body.indexOf("Routine completion") < body.indexOf("Your week at a glance"));
        }
        java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-actions-report.html"), reflectionHtml);
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-actions-report.txt"), reflectionText);
        verify(javaMailSender, org.mockito.Mockito.times(2)).send(org.mockito.ArgumentMatchers.any(MimeMessage.class));
    }

    @Test
    void activityHtmlAndPlainTextPreserveFractionsPartialCoverageAndLegacyUnknowns() throws Exception {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        MimeMessage legacyMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(javaMailSender.createMimeMessage()).thenReturn(message, legacyMessage);
        User user = user();
        LocalDate friday = LocalDate.of(2026, 8, 14);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        ObjectNode json = mapper.valueToTree(new WeeklyMetricsCalculator().progress(user, friday, input(friday)));
        ObjectNode current = (ObjectNode) json.at("/currentPeriod/workouts");
        current.put("strengthSessionCount", 2).put("cardioSessionCount", 1).put("stretchingSessionCount", 1)
            .put("activeCardioSeconds", 90).put("cardioDurationComplete", false);
        ObjectNode previous = (ObjectNode) json.at("/previousComparablePeriod/workouts");
        previous.put("strengthSessionCount", 1).put("activeCardioSeconds", 30);
        ((ObjectNode) json.at("/yearAgoComparablePeriod/workouts")).remove(List.of("strengthSessionCount", "cardioSessionCount", "stretchingSessionCount", "activeCardioSeconds", "cardioDurationComplete"));
        WeeklyMetrics.Progress progress = mapper.treeToValue(json, WeeklyMetrics.Progress.class);
        WeeklySummarySnapshot snapshot = new WeeklySummarySnapshot(5, friday.minusDays(6), friday, progress,
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(), null, List.of(), List.of());
        WeeklySummaryMailSender sender = new WeeklySummaryMailSender(javaMailSender, templateEngine(), new WeeklySummaryEmailViewFactory(), properties());
        sender.send(user, snapshot, null);
        message.saveChanges();
        String html = htmlContent(message);
        String text = plainText(message);
        for (String value : List.of("Strength sessions", "Cardio sessions", "Stretching sessions", "Active cardio minutes", "≥ 1.5 min · Partial coverage", "No weekly comparison", "Not available", "52-week")) {
            assertTrue(html.contains(value), "HTML: " + value);
            assertTrue(text.contains(value), "Text: " + value);
        }
        assertTrue(!html.contains("Timed activity"));
        assertTrue(text.contains("Strength sessions: 2 (+1)"));
        assertEquals(3, occurrences(text, "Plan targets unavailable because plan evidence was not captured."));
        assertEquals(1, text.split("Total sessions:", -1).length - 1);
        java.nio.file.Files.createDirectories(Path.of("build/test-artifacts"));
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-activity.html"), html);
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-activity.txt"), text);
        for (String period : List.of("currentPeriod", "previousComparablePeriod", "yearAgoComparablePeriod")) {
            ((ObjectNode) json.at("/" + period + "/workouts")).remove(List.of("strengthSessionCount", "cardioSessionCount", "stretchingSessionCount", "activeCardioSeconds", "cardioDurationComplete"));
        }
        WeeklySummarySnapshot legacy = new WeeklySummarySnapshot(4, friday.minusDays(6), friday, mapper.treeToValue(json, WeeklyMetrics.Progress.class),
            new WeeklySummarySnapshot.OutcomeMeasurements(null, null), List.of(), null, List.of(), List.of());
        sender.send(user, legacy, null);
        legacyMessage.saveChanges();
        assertFalse(plainText(legacyMessage).contains("Not available · Not available"));
        assertFalse(java.util.regex.Pattern.compile("Not available</strong><br><span[^>]*>Not available</span>").matcher(htmlContent(legacyMessage)).find());
        assertTrue(plainText(legacyMessage).contains("Strength sessions: Not available"));
        assertTrue(plainText(legacyMessage).contains("Active cardio minutes: Not available"));
        for (String body : List.of(htmlContent(legacyMessage), plainText(legacyMessage))) {
            assertTrue(body.contains("Nutrient evidence and targets were not captured in this report."));
            assertTrue(!body.contains("targets captured with report"));
            assertTrue(!body.contains("Targets are saved with the report"));
        }
        java.nio.file.Files.writeString(Path.of("build/test-artifacts/weekly-workout-legacy.html"), htmlContent(legacyMessage));
    }

    private String htmlContent(Part part) throws Exception {
        if (part.isMimeType("text/html")) {
            return part.getContent().toString();
        }
        Multipart multipart = (Multipart) part.getContent();
        for (int index = 0; index < multipart.getCount(); index++) {
            Part bodyPart = multipart.getBodyPart(index);
            if (bodyPart.isMimeType("text/html") || bodyPart.isMimeType("multipart/*")) {
                String html = htmlContent(bodyPart);
                if (!html.isEmpty()) {
                    return html;
                }
            }
        }
        return "";
    }

    private String plainText(Part part) throws Exception {
        if (part.isMimeType("text/plain")) return part.getContent().toString();
        Multipart multipart = (Multipart) part.getContent();
        for (int index = 0; index < multipart.getCount(); index++) {
            String text = plainText(multipart.getBodyPart(index));
            if (!text.isEmpty()) return text;
        }
        return "";
    }

    private WeeklyReflection weeklyReflection(LocalDate friday) {
        SavedWeeklySummary summary = new SavedWeeklySummary();
        summary.setFridayDate(friday);
        WeeklyReflection reflection = new WeeklyReflection();
        reflection.setWeeklySummary(summary);
        reflection.setGeneratedAt(java.time.Instant.parse("2026-08-17T07:00:00Z"));
        reflection.setModel("ChatGPT");
        reflection.setTitle("Week <review>");
        reflection.setSummary("Saved evidence.");
        reflection.setBodyCompositionSummary("Body evidence.");
        reflection.setBodyCompositionNextAction("Review body data.");
        reflection.setBloodPressureSummary("BP evidence.");
        reflection.setBloodPressureNextAction("Review BP.");
        reflection.setRoutinesSummary("Routine evidence.");
        reflection.setRoutinesNextAction("Continue routines.");
        reflection.setNutritionSummary("Nutrition evidence.");
        reflection.setNutritionNextAction("Log meals.");
        reflection.setTrainingRecoverySummary("Training evidence.");
        reflection.setTrainingRecoveryNextAction("Recover well.");
        reflection.setGoalProgressSummary("Goal evidence.");
        reflection.setGoalProgressNextAction("Review plan.");
        reflection.setNextWeekActions(List.of("Continue"));
        return reflection;
    }

    private SpringTemplateEngine templateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    private AppProperties properties() {
        return new AppProperties(
            new AppProperties.Auth("client", "test-jwt-secret-test-jwt-secret", 7, false),
            new AppProperties.Cors(List.of()),
            new AppProperties.Storage(Path.of("data")),
            new AppProperties.ChatGptActions("", "owner@example.com", "https://test.example", "test-file-signing-secret-32-bytes-long"),
            new AppProperties.Push(false, "", "", "", ""),
            new AppProperties.WeeklySummary(true, "owner@example.com", "summary@example.com", "sender@example.com", "https://weight.example")
        );
    }

    private WeeklyMetricsCalculator.Input input(LocalDate end) {
        List<DailyStatus> statuses = new ArrayList<>();
        for (int index = 0; index < 7; index++) {
            statuses.add(status(end.minusDays(6).plusDays(index), 3));
            statuses.add(status(end.minusWeeks(1).minusDays(6).plusDays(index), 2));
        }
        return new WeeklyMetricsCalculator.Input(statuses, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), targetDate -> 2000);
    }

    private WeeklySummaryMeasurements emptyMeasurements() {
        WeeklySummaryMeasurements.PeriodMeasurements empty = new WeeklySummaryMeasurements.PeriodMeasurements(null, null);
        return new WeeklySummaryMeasurements(empty, empty, empty);
    }

    private DailyStatus status(LocalDate date, int completed) {
        DailyStatus status = new DailyStatus();
        status.setStatusDate(date);
        status.setRoutinesDone(completed);
        status.setTotalRoutines(4);
        status.setTotalWeightRoutines(0);
        status.setTotalBloodPressureRoutines(0);
        status.setTotalFlexibilityRoutines(0);
        status.setTotalMindRoutines(0);
        status.setRoutinesPercentage(BigDecimal.valueOf(completed * 25L));
        status.setWeightPercentage(BigDecimal.ZERO);
        status.setBloodPressurePercentage(BigDecimal.ZERO);
        status.setFlexibilityPercentage(BigDecimal.ZERO);
        status.setMindPercentage(BigDecimal.ZERO);
        return status;
    }

    private User user() {
        User user = new User();
        user.setEmail("owner@example.com");
        user.setDisplayName("Owner");
        user.setTypicalCaloriesSaturday(2000);
        user.setTypicalCaloriesSunday(2000);
        user.setTypicalCaloriesMonday(2000);
        user.setTypicalCaloriesTuesday(2000);
        user.setTypicalCaloriesWednesday(2000);
        user.setTypicalCaloriesThursday(2000);
        user.setTypicalCaloriesFriday(2000);
        return user;
    }
}
