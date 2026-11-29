package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.domain.AccessRole;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.BackPainEpisodeDtos.BackPainEpisodeCreateRequest;
import com.jllado.weightcontrol.api.dto.BackPainEpisodeDtos.BackPainEpisodeUpdateRequest;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.repository.WorkoutRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example",
    "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long", "app.chat-gpt-actions.token=test-pain-timing-token",
    "app.chat-gpt-actions.user-email=pain-owner@example.com"})
@AutoConfigureMockMvc
class CoachPainTimingPersistenceTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection MariaDBContainer<?> database() {
            return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("pain_timing");
        }
    }

    @Autowired UserRepository users;
    @Autowired WorkoutRepository workouts;
    @Autowired BackPainEpisodeService pain;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test void healthEventsReturnsTheOriginalLoggingTimeBetweenOnlyTheOwnersSameDateSessionsAfterAnEdit() throws Exception {
        var owner = owner();
        var other = user("other@example.com");
        var date = LocalDate.of(2025, 8, 20);
        var morning = workout(owner, date, "08:30", "2025-08-20T07:30:00Z");
        var evening = workout(owner, date, "18:30", "2025-08-20T17:30:00Z");
        workout(other, date, "10:00", "2025-08-20T11:30:00Z");
        workout(owner, date.minusDays(1), "08:30", "2025-08-19T07:30:00Z");

        var checkin = new BackPainEpisodeCreateRequest(date, MoodPeriod.MORNING, BackRegion.LOWER, BackSide.LEFT, BackPainSeverity.MODERATE, "Original");
        var id = pain.create(owner, checkin).getId();
        pain.create(other, checkin);
        var loggedAt = Instant.parse("2025-08-20T10:30:00Z");
        jdbc.update("update back_pain_episodes set created_at=from_unixtime(?), episode_time=null where id=?", loggedAt.getEpochSecond(), id);
        pain.update(owner, id, new BackPainEpisodeUpdateRequest(MoodPeriod.EVENING, BackRegion.LOWER, BackSide.LEFT, BackPainSeverity.MODERATE, "Edited"));
        pain.create(owner, new BackPainEpisodeCreateRequest(date.plusDays(1), MoodPeriod.MORNING, null, null, BackPainSeverity.NONE, "No pain"));

        var response = mvc.perform(get("/api/chatgpt-actions/coach/context").header("Authorization", "Bearer test-pain-timing-token")
            .param("domains", "HEALTH_EVENTS").param("from", date.toString()).param("to", date.plusDays(1).toString()))
            .andExpect(status().isOk()).andReturn().getResponse();
        var episodes = mapper.readTree(response.getContentAsByteArray()).at("/data/HEALTH_EVENTS/backPainEpisodes");
        assertEquals(2, episodes.size());
        var episode = episodes.get(0);
        assertEquals(loggedAt.toString(), episode.path("loggedAt").asText());
        assertTrue(episode.path("time").isNull());
        assertFalse(episode.get("backdated").asBoolean());
        assertEquals("EVENING", episode.path("period").asText());
        assertEquals("Edited", episode.path("note").asText());
        var sessions = episode.path("workoutTiming");
        assertEquals(2, sessions.size());
        assertEquals(morning.getSessionReference(), sessions.get(0).path("sessionReference").asText());
        assertEquals("2025-08-20T06:30:00Z", sessions.get(0).path("startTime").asText());
        assertEquals("2025-08-20T07:30:00Z", sessions.get(0).path("endTime").asText());
        assertEquals("AFTER", sessions.get(0).path("relation").asText());
        assertEquals(evening.getSessionReference(), sessions.get(1).path("sessionReference").asText());
        assertEquals("BEFORE", sessions.get(1).path("relation").asText());
        assertEquals("NONE", episodes.get(1).path("severity").asText());
        assertTrue(episodes.get(1).path("workoutTiming").isArray());
        assertTrue(episodes.get(1).path("workoutTiming").isEmpty());
        assertTrue(episodes.findValues("id").isEmpty());
    }

    @Test void afterMidnightLoggingUsesAnOverlappingWorkoutAndBackdatingAlwaysLeavesTheRelationUnknown() throws Exception {
        var owner = owner();
        var date = LocalDate.of(2025, 9, 7);
        var lateSession = workout(owner, date.minusDays(1), "23:55", "2025-09-06T22:20:00Z");
        workout(owner, date.minusDays(1), "18:00", "2025-09-06T17:30:00Z");
        var morning = pain.create(owner, new BackPainEpisodeCreateRequest(date, MoodPeriod.MORNING, BackRegion.LOWER,
            BackSide.LEFT, BackPainSeverity.MODERATE, "Early check-in"));
        var evening = pain.create(owner, new BackPainEpisodeCreateRequest(date, MoodPeriod.EVENING, BackRegion.LOWER,
            BackSide.LEFT, BackPainSeverity.MODERATE, "Entered the next Madrid day"));
        var during = Instant.parse("2025-09-06T22:10:00Z");
        var later = Instant.parse("2025-09-07T22:10:00Z");
        jdbc.update("update back_pain_episodes set created_at=from_unixtime(?), episode_time='00:10' where id=?", during.getEpochSecond(), morning.getId());
        jdbc.update("update back_pain_episodes set created_at=from_unixtime(?), episode_time='23:00' where id=?", later.getEpochSecond(), evening.getId());

        var response = mvc.perform(get("/api/chatgpt-actions/coach/context").header("Authorization", "Bearer test-pain-timing-token")
            .param("domains", "HEALTH_EVENTS").param("from", date.toString()).param("to", date.toString()))
            .andExpect(status().isOk()).andReturn().getResponse();
        var episodes = mapper.readTree(response.getContentAsByteArray()).at("/data/HEALTH_EVENTS/backPainEpisodes");
        assertEquals(2, episodes.size());
        for (var checkin : episodes) {
            assertEquals(1, checkin.get("workoutTiming").size());
            assertEquals(lateSession.getSessionReference(), checkin.at("/workoutTiming/0/sessionReference").asText());
        }
        assertFalse(episodes.get(0).get("backdated").asBoolean());
        assertEquals("DURING", episodes.get(0).at("/workoutTiming/0/relation").asText());
        assertEquals("2025-09-06T21:55:00Z", episodes.get(0).at("/workoutTiming/0/startTime").asText());
        assertTrue(episodes.get(1).get("backdated").asBoolean());
        assertEquals("UNKNOWN", episodes.get(1).at("/workoutTiming/0/relation").asText());
    }

    private User owner() {
        return users.findByEmail("pain-owner@example.com").orElseGet(() -> user("pain-owner@example.com"));
    }

    private User user(String email) {
        var user = new User();
        user.setAccessRole(AccessRole.OWNER);
        user.setEmail(email);
        return users.save(user);
    }

    private Workout workout(User owner, LocalDate date, String start, String end) {
        var workout = new Workout();
        workout.setUser(owner);
        workout.setWorkoutDate(date);
        workout.setStartTime(LocalTime.parse(start));
        workout.setEndTime(Instant.parse(end));
        return workouts.save(workout);
    }
}
