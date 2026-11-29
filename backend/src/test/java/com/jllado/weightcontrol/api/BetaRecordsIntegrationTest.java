package com.jllado.weightcontrol.api;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.security.JwtSessionService;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id",
    "app.chat-gpt-actions.public-base-url=https://test.example",
    "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long"})
@AutoConfigureMockMvc
class BetaRecordsIntegrationTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection
        MariaDBContainer<?> database() { return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("beta_records"); }
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtSessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test void sparseWeightsUseTheRequestedDateAndOnlyMeasuredCalendarDays() throws Exception {
        Cookie a = cookie(tester("weights"));
        Cookie b = cookie(tester("other-weights"));
        String end = "/dashboard?date=2026-11-19";
        weight(a, "2026-11-12", "79");
        weight(a, "2026-11-13", "80.4");
        weight(a, "2026-11-17", "80");
        write(a, "/weight/2026-11-20", "{\"weight\":99,\"bodyFat\":12.5,\"muscleMass\":50}");
        weight(b, "2026-11-19", "100");
        JsonNode snapshot = read(a, end);
        assertEquals(3, snapshot.path("weightHistory").size());
        var stats = snapshot.path("weightStats");
        assertEquals("2026-11-17", stats.path("latest").path("date").textValue());
        assertTrue(stats.path("latest").get("bodyFat").isNull());
        assertTrue(stats.path("latest").get("muscleMass").isNull());
        assertEquals("2026-11-13", stats.path("previous").path("date").textValue());
        assertEquals(-0.4, stats.path("changeFromPrevious").doubleValue());
        assertEquals(1, stats.path("changeFromFirst").doubleValue());
        assertEquals(80.2, stats.path("average7Days").doubleValue());
        assertEquals(2, stats.path("count7Days").intValue());
        weight(a, "2026-11-17", "78.2");
        assertEquals(79.3, read(a, end).path("weightStats").path("average7Days").doubleValue());
        mvc.perform(delete("/api/beta/weight/2026-11-13").cookie(a)).andExpect(status().isNoContent());
        assertTrue(read(a, end).path("weightStats").get("average7Days").isNull());
        assertEquals(99, read(a, "/dashboard?date=2026-11-20").path("weightStats").path("latest").path("weight").intValue());
        assertEquals(100, read(b, end).path("weightStats").path("latest").path("weight").intValue());
    }

    @Test void onboardingIsAtomicAndWeekBoundariesAndDeselectionPreserveDatedEvidence() throws Exception {
        User user = tester("routines");
        Cookie a = cookie(user);
        String selection = "{\"effectiveDate\":\"2026-11-14\",\"routines\":[{\"key\":\"walk\",\"name\":\"Go for a walk\",\"frequency\":\"WEEKLY\",\"selected\":true}],\"completeOnboarding\":true}";
        write(a, "/routines", selection);
        write(a, "/routines", selection);
        assertTrue(users.findById(user.getId()).orElseThrow().isOnboardingComplete());
        String checkIn = "/routines/walk/check-ins/2026-11-16";
        write(a, checkIn, "{\"completed\":true}");
        write(a, "/routines/walk/check-ins/2026-11-17", "{\"completed\":true}");
        assertEquals(1, read(a, "/dashboard?date=2026-11-17").path("checkIns").size());
        assertEquals("2026-11-14", read(a, "/dashboard?date=2026-11-17").path("weekStart").asText());
        assertTrue(walk(a, "2026-11-17").path("completed").booleanValue());
        assertFalse(walk(a, "2026-11-15").path("completed").booleanValue());
        write(a, "/routines/walk/check-ins/2026-11-15", "{\"completed\":true}");
        var revised = read(a, "/dashboard?date=2026-11-17").path("checkIns");
        assertEquals(1, revised.size());
        assertEquals("2026-11-15", revised.get(0).path("date").asText());
        assertFalse(walk(a, "2026-11-21").path("completed").booleanValue());
        write(a, "/routines/walk?effectiveDate=2026-11-17", "{\"name\":\"Go for a walk\",\"frequency\":\"WEEKLY\",\"selected\":false}");
        assertEquals(1, read(a, "/export").path("checkIns").size());
        write(a, "/routines/walk?effectiveDate=2026-11-18", "{\"name\":\"Go for a walk\",\"frequency\":\"WEEKLY\",\"selected\":true}");
        assertTrue(walk(a, "2026-11-20").path("completed").booleanValue());
        write(a, "/routines/walk/check-ins/2026-11-20", "{\"completed\":false}");
        write(a, "/routines/walk/check-ins/2026-11-20", "{\"completed\":false}");
        assertFalse(walk(a, "2026-11-20").path("completed").booleanValue());
        var periods = walk(a, "2026-11-20").path("periods");
        assertEquals(2, periods.size());
        assertEquals("2026-11-14", periods.get(0).path("startDate").asText());
        assertEquals("2026-11-16", periods.get(0).path("endDate").asText());
        assertEquals("2026-11-18", periods.get(1).path("startDate").asText());
        assertTrue(periods.get(1).get("endDate").isNull());
        assertFalse(walk(a, "2026-11-13").path("selected").booleanValue());
        assertEquals(0, walk(a, "2026-11-13").path("periods").size());
        assertFalse(walk(a, "2026-11-17").path("selected").booleanValue());
    }

    @Test void failedBatchDoesNotPartiallySelectRoutinesOrCompleteOnboarding() throws Exception {
        User user = tester("rollback");
        Cookie a = cookie(user);
        mvc.perform(put("/api/beta/routines").cookie(a).contentType("application/json").content("""
            {"completeOnboarding":true,"routines":[
              {"key":"walk","name":"Go for a walk","frequency":"WEEKLY","selected":true},
              {"key":"invalid","name":"Custom","frequency":"DAILY","selected":true}]}
            """)).andExpect(status().isBadRequest());
        assertFalse(users.findById(user.getId()).orElseThrow().isOnboardingComplete());
        assertFalse(walk(a, "2026-11-17").path("selected").booleanValue());
        assertEquals(0, read(a, "/export").path("routines").size());
    }

    @Test void firstDayAcceptsAJournalAndKgAloneAndRejectsInvalidMeasurements() throws Exception {
        User user = tester("first-day");
        Cookie a = cookie(user);
        String path = "/dashboard?date=2026-11-16";
        JsonNode empty = read(a, path);
        assertTrue(empty.path("weightHistory").isEmpty());
        assertTrue(empty.path("weightStats").get("latest").isNull());
        assertTrue(empty.path("weightStats").get("changeFromFirst").isNull());
        String day = "/weight/2026-11-16";
        write(a, "/reflections/2026-11-16", "{\"text\":\"Day one\"}");
        write(a, day, "{\"weight\":68.5,\"bodyFat\":0}");
        for (var body : List.of("{}", "{\"weight\":0}", "{\"weight\":60,\"bodyFat\":101}", "{\"weight\":60,\"muscleMass\":-1}")) {
            mvc.perform(put("/api/beta" + day).cookie(a).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
        var saved = read(a, path);
        assertEquals(68.5, saved.path("weightStats").path("latest").path("weight").doubleValue());
        assertEquals(0, saved.path("weightStats").path("latest").get("bodyFat").decimalValue().signum());
        assertTrue(saved.path("weightStats").get("changeFromFirst").isNull());
        assertTrue(saved.path("weightStats").get("previous").isNull());
        assertEquals("Day one", saved.path("reflections").get(0).path("text").textValue());
        for (var table : List.of("routines", "weights", "daily_statuses", "dashboard_reflections", "push_subscriptions")) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table + " where user_id=?", Integer.class, user.getId()));
        }
    }

    @Test void spanishValidationKeepsActionableErrorCopyWithoutEchoingPrivateInput() throws Exception {
        Cookie a = cookie(tester("spanish-errors"));
        var response = mvc.perform(put("/api/beta/routines/bad-key").cookie(a).locale(java.util.Locale.forLanguageTag("es"))
            .contentType("application/json").content("{\"name\":\"Private routine\",\"frequency\":\"DAILY\",\"selected\":true}"))
            .andExpect(status().isBadRequest()).andReturn().getResponse();
        assertEquals("La clave de la rutina no es válida", json.readTree(response.getContentAsByteArray()).path("message").asText());
        assertFalse(response.getContentAsString().contains("Private routine"));
        var weight = mvc.perform(put("/api/beta/weight/2026-11-10").cookie(a).locale(java.util.Locale.forLanguageTag("es"))
            .contentType("application/json").content("{\"weight\":-10}"))
            .andExpect(status().isBadRequest()).andReturn().getResponse();
        assertTrue(json.readTree(weight.getContentAsByteArray()).path("message").asText().startsWith("Peso: "));
    }

    @Test void exportedAndDeletedLiveRecordsBelongOnlyToTheAuthenticatedTester() throws Exception {
        User user = tester("journal");
        Cookie a = cookie(user);
        Cookie b = cookie(tester("other-journal"));
        String key = "a59ee009-6ba3-4ea4-a417-018343f0325a";
        write(a, "/routines/" + key + "?effectiveDate=2026-11-15", "{\"name\":\"Water plants\",\"frequency\":\"DAILY\",\"selected\":true}");
        write(a, "/routines/" + key + "/check-ins/2026-11-15", "{\"completed\":true}");
        mvc.perform(put("/api/beta/routines/" + key + "/check-ins/2026-11-15").cookie(b)
            .contentType("application/json").content("{\"completed\":true}")).andExpect(status().isNotFound());
        write(a, "/reflections/2026-11-15", "{\"text\":\"Private day one\"}");
        write(b, "/reflections/2026-11-15", "{\"text\":\"Other journal\"}");
        write(a, "/reflections/2026-11-16", "{\"text\":\"Remove me\"}");
        mvc.perform(delete("/api/beta/reflections/2026-11-16").cookie(a)).andExpect(status().isNoContent());
        weight(a, "2026-11-15", "70");
        JsonNode export = read(a, "/export");
        assertEquals(user.getEmail(), export.path("profile").path("email").asText());
        assertEquals(1, export.path("reflections").size());
        assertEquals("Private day one", export.path("reflections").get(0).path("text").asText());
        assertEquals(1, export.path("weightHistory").size());
        assertEquals(1, export.path("checkIns").size());
        assertFalse(export.toString().contains("Other journal"));
        mvc.perform(delete("/api/beta/account").cookie(a)).andExpect(status().isNoContent());
        assertFalse(users.existsById(user.getId()));
        for (String table : List.of("beta_routines", "beta_routine_changes", "beta_check_ins", "beta_weights", "beta_reflections")) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table + " where user_id=?", Integer.class, user.getId()));
        }
        assertTrue(mvc.perform(get("/api/beta/export").cookie(a)).andReturn().getResponse().getStatus() >= 400);
        assertEquals("Other journal", read(b, "/export").path("reflections").get(0).path("text").asText());
    }

    private User tester(String suffix) {
        var user = new User();
        user.setEmail("beta-" + suffix + "@example.com");
        user.setGoogleSub("synthetic-beta-" + suffix);
        user.setAccessRole(AccessRole.TESTER);
        return users.save(user);
    }

    private Cookie cookie(User user) {
        return new Cookie("wc_session", sessions.createToken(new AuthenticatedUser(user.getId(), user.getEmail(), user.getSessionVersion())));
    }

    private JsonNode read(Cookie cookie, String path) throws Exception {
        return json.readTree(mvc.perform(get("/api/beta" + path).cookie(cookie)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode walk(Cookie cookie, String date) throws Exception {
        for (var routine : read(cookie, "/dashboard?date=" + date).path("routines")) {
            if (routine.path("key").asText().equals("walk")) return routine;
        }
        throw new AssertionError("No walk routine in the dashboard");
    }

    private void write(Cookie cookie, String path, String body) throws Exception {
        mvc.perform(put("/api/beta" + path).cookie(cookie).contentType("application/json").content(body))
            .andExpect(status().isNoContent());
    }

    private void weight(Cookie cookie, String date, String value) throws Exception {
        write(cookie, "/weight/" + date, "{\"weight\":" + value + "}");
    }
}
