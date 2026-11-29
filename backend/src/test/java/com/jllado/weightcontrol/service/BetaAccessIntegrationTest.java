package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.jllado.weightcontrol.api.dto.PushDtos.ReleaseNotificationRequest;
import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.InAppNotificationType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.InAppNotificationRepository;
import com.jllado.weightcontrol.repository.RoutineRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.security.JwtSessionService;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {
    "app.auth.google-client-id=beta-test",
    "app.weekly-summary.scheduling-enabled=false", "app.push.enabled=true",
    "app.chat-gpt-actions.token=fixture-action", "app.chat-gpt-actions.user-email=tester@example.com",
    "app.chat-gpt-actions.public-base-url=https://test.example", "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long"
})
@AutoConfigureMockMvc
class BetaAccessIntegrationTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection
        MariaDBContainer<?> database() { return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("beta_access"); }
    }

    private static final String INVITES = "/api/admin/beta/invitations";
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoutineRepository routines;
    @Autowired JwtSessionService sessions;
    @Autowired JdbcTemplate jdbc;
    @Autowired BetaRecordsService records;
    @Autowired PushNotificationService push;
    @Autowired InAppNotificationRepository notifications;
    @Autowired ObjectMapper json;
    @MockitoBean GoogleIdTokenVerifier google;
    @MockitoBean PushGateway pushGateway;

    @Test void onlyVerifiedInvitedIdentitiesCanEnterAndMembershipIsCheckedBeforeEveryRenewal() throws Exception {
        User owner = createUser("admin-fixture@example.com", AccessRole.OWNER);
        Cookie admin = session(owner);
        String email = "tester@example.com";
        when(google.verify("verified")).thenReturn(identity(email, "bound-sub", true));
        when(google.verify("unverified")).thenReturn(identity(email, "bound-sub", false));
        when(google.verify("other-sub")).thenReturn(identity(email, "replacement", true));
        login("verified", "es").andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
        assertTrue(users.findByEmail(email).isEmpty());

        var invitation = mvc.perform(post(INVITES).cookie(admin).contentType("application/json").content("{\"email\":\"TESTER@example.com\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INVITED")).andReturn();
        long id = json.readTree(invitation.getResponse().getContentAsString()).get("id").asLong();
        login("unverified", "es").andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
        assertNull(users.findById(id).orElseThrow().getGoogleSub());

        Cookie[] first = browserLogin(login("verified", "es").andExpect(status().isOk())
            .andExpect(jsonPath("$.accessRole").value("TESTER")).andExpect(jsonPath("$.language").value("es"))
            .andExpect(jsonPath("$.onboardingComplete").value(false)).andReturn().getResponse());
        assertNotNull(first);
        assertEquals(0, routines.countByUser(users.findById(id).orElseThrow()));
        login("other-sub", "en").andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
        login("verified", "en").andExpect(jsonPath("$.language").value("es"));
        mvc.perform(patch("/api/account/preferences").cookie(first).contentType("application/json").content("{\"language\":\"en\",\"onboardingComplete\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.language").value("en")).andExpect(jsonPath("$.onboardingComplete").value(true));
        mvc.perform(patch("/api/account/preferences").cookie(first).contentType("application/json").content("{\"language\":\"fr\"}"))
            .andExpect(status().isBadRequest());
        var renewal = mvc.perform(get("/api/auth/me").cookie(first)).andExpect(status().isOk()).andExpect(jsonPath("$.language").value("en"))
            .andReturn().getResponse();
        Cookie[] renewed = {first[0], renewal.getCookie(first[1].getName())};
        assertNotNull(renewed[1]);
        for (String route : List.of(INVITES, "/api/dashboard", "/api/workout-exercises", "/api/weights", "/api/photos/1", "/api/chatgpt-files/progress-photos/test")) {
            mvc.perform(get(route).cookie(renewed)).andExpect(status().isForbidden());
        }
        mvc.perform(post(INVITES).cookie(renewed).contentType("application/json").content("{\"email\":\"unexpected@example.com\"}"))
            .andExpect(status().isForbidden());
        assertTrue(users.findByEmail("unexpected@example.com").isEmpty());
        mvc.perform(get("/api/chatgpt-actions/coach/context").cookie(renewed)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/chatgpt-actions/coach/context").header("Authorization", "Bearer fixture-action").cookie(renewed))
            .andExpect(status().isUnauthorized());
        mvc.perform(delete(INVITES + "/" + owner.getId()).cookie(admin)).andExpect(status().isNotFound());
        mvc.perform(delete(INVITES + "/" + id).cookie(admin)).andExpect(status().isNoContent());
        denied(first);
        denied(renewed);
        login("verified", "es").andExpect(status().isForbidden());
        mvc.perform(post(INVITES).cookie(admin).contentType("application/json").content("{\"email\":\"tester@example.com\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        denied(renewed);
        Cookie[] rejoined = browserLogin(login("verified", "es").andExpect(status().isOk()).andExpect(jsonPath("$.language").value("en"))
            .andReturn().getResponse());
        mvc.perform(post("/api/auth/logout").cookie(rejoined)).andExpect(status().isOk()).andExpect(cookie().maxAge("wc_session", 0));
        denied(rejoined);
        mvc.perform(get("/api/auth/me").cookie(admin)).andExpect(status().isOk()).andExpect(jsonPath("$.accessRole").value("OWNER"));
        mvc.perform(get("/api/beta/export").cookie(admin)).andExpect(status().isForbidden());
    }

    @Test void ownerReleaseAndDailyRemindersExcludeTesterAccounts() {
        User owner = createUser("release-owner@example.com", AccessRole.OWNER);
        User tester = createUser("release-tester@example.com", AccessRole.TESTER);
        push.sendAppUpdate(new ReleaseNotificationRequest("a".repeat(40), "Fixture update"));
        assertEquals(1, notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.APP_UPDATE).size());
        assertTrue(notifications.findByUserAndTypeAndDismissedAtIsNull(tester, InAppNotificationType.APP_UPDATE).isEmpty());
        push.sendDailyCheckInReminders(LocalDate.of(2026, 11, 10), LocalTime.of(7, 30));
        assertEquals(1, notifications.findByUserAndTypeAndDismissedAtIsNull(owner, InAppNotificationType.MOOD).size());
        assertTrue(notifications.findByUserAndTypeAndDismissedAtIsNull(tester, InAppNotificationType.MOOD).isEmpty());
    }

    @Test void failedClosurePreservesMembershipAndEveryLiveRecordUntilRetrySucceeds() throws Exception {
        User tester = createUser("closure-retry@example.com", AccessRole.TESTER);
        long id = tester.getId();
        Cookie cookie = session(tester);
        var principal = new AuthenticatedUser(id, tester.getEmail(), tester.getSessionVersion());
        mvc.perform(put("/api/beta/routines/walk").param("effectiveDate", "2026-11-10").cookie(cookie).contentType("application/json")
            .content("{\"name\":\"Walk\",\"frequency\":\"DAILY\",\"selected\":true}"))
            .andExpect(status().isNoContent());
        mvc.perform(put("/api/beta/routines/walk/check-ins/2026-11-10").cookie(cookie).contentType("application/json")
            .content("{\"completed\":true}")).andExpect(status().isNoContent());
        mvc.perform(put("/api/beta/weight/2026-11-10").cookie(cookie).contentType("application/json")
            .content("{\"weight\":71}")).andExpect(status().isNoContent());
        mvc.perform(put("/api/beta/reflections/2026-11-10").cookie(cookie).contentType("application/json")
            .content("{\"text\":\"Fixture journal\"}")).andExpect(status().isNoContent());
        var original = records.export(principal);

        // An unexpected owner-domain reference blocks the delete at commit.
        jdbc.update("insert into moods (user_id,mood_date,period,value,created_at,updated_at) values (?,?,'MORNING',3,now(),now())",
            id, LocalDate.of(2026, 11, 10));
        assertThrows(DataIntegrityViolationException.class, () -> records.close(principal));
        assertEquals(original, records.export(principal));
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isOk());

        jdbc.update("delete from moods where user_id = ?", id);
        mvc.perform(delete("/api/beta/account").cookie(cookie)).andExpect(status().isNoContent()).andExpect(cookie().maxAge("wc_session", 0));
        denied(cookie);
        for (String table : List.of("beta_routines", "beta_routine_changes", "beta_check_ins", "beta_weights", "beta_reflections")) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table + " where user_id=?", Integer.class, id));
        }
    }

    private ResultActions login(String credential, String language) throws Exception {
        return mvc.perform(post("/api/auth/google").contentType("application/json")
            .content(json.writeValueAsString(java.util.Map.of("credential", credential, "language", language))));
    }

    private void denied(Cookie... cookie) throws Exception {
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
    }

    private static Cookie[] browserLogin(org.springframework.mock.web.MockHttpServletResponse response) {
        Cookie selected = response.getCookie("wc_login");
        return new Cookie[]{selected, response.getCookie("wc_session_" + selected.getValue())};
    }

    private static GoogleIdToken identity(String email, String sub, boolean verified) {
        var payload = new GoogleIdToken.Payload().setSubject(sub).setEmail(email).setEmailVerified(verified);
        return new GoogleIdToken(new JsonWebSignature.Header(), payload, new byte[0], new byte[0]);
    }

    private User createUser(String email, AccessRole role) {
        var user = new User();
        user.setEmail(email);
        user.setAccessRole(role);
        user.setGoogleSub(email);
        return users.save(user);
    }

    private Cookie session(User user) {
        return new Cookie("wc_session", sessions.createToken(new AuthenticatedUser(user.getId(), user.getEmail(), user.getSessionVersion())));
    }
}
