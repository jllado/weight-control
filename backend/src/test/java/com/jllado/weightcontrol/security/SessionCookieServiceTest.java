package com.jllado.weightcontrol.security;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jllado.weightcontrol.config.AppProperties;
import java.util.Collections;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class SessionCookieServiceTest {

    @Test
    void createsThirtyDayJwtAndPreservesItsIdentity() {
        AppProperties properties = properties();
        JwtSessionService sessions = new JwtSessionService(properties);
        AuthenticatedUser user = new AuthenticatedUser(7L, "jllado@gmail.com");

        String token = sessions.createToken(user);
        AuthenticatedSession session = sessions.parse(token);
        var claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(properties.auth().jwtSecret().getBytes(StandardCharsets.UTF_8))).build().parseSignedClaims(token).getPayload();

        assertEquals(user.getUserId(), session.user().getUserId());
        assertEquals(user.getEmail(), session.user().getEmail());
        assertEquals(Duration.ofDays(30), Duration.between(claims.getIssuedAt().toInstant(), session.expiresAt()));
    }

    @Test
    void writeSessionCookieSetsConfiguredSessionHeader() {
        SessionCookieService service = new SessionCookieService(properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.writeSessionCookie(response, null, "jwt-token");

        assertTrue(response.getHeader("Set-Cookie").startsWith("wc_session=jwt-token; Path=/; Max-Age=2592000; Expires="));
        assertTrue(response.getHeader("Set-Cookie").contains("; HttpOnly"));
        assertTrue(response.getHeader("Set-Cookie").contains("; Secure"));
        assertTrue(response.getHeader("Set-Cookie").contains("; SameSite=Lax"));
    }

    @Test
    void clearSessionCookieExpiresSessionHeader() {
        SessionCookieService service = new SessionCookieService(properties());
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.endLogin(response, null);

        assertTrue(response.getHeader("Set-Cookie").startsWith("wc_session=; Path=/; Max-Age=0; Expires="));
        assertTrue(response.getHeader("Set-Cookie").contains("; HttpOnly"));
        assertTrue(response.getHeader("Set-Cookie").contains("; Secure"));
        assertTrue(response.getHeader("Set-Cookie").contains("; SameSite=Lax"));
    }

    @Test
    void loginRotationRetiresPriorTokensAndOnlyExplicitTransitionsWriteTheSelector() {
        var service = new SessionCookieService(properties());
        var previous = java.util.UUID.randomUUID();
        var current = java.util.UUID.randomUUID();
        var old = new jakarta.servlet.http.Cookie(SessionCookieService.tokenName(previous), "prior-token");
        var login = new MockHttpServletResponse();
        service.startLogin(login, new jakarta.servlet.http.Cookie[]{old}, current, "new-token");
        assertEquals(0, login.getCookie(old.getName()).getMaxAge());
        var selector = login.getCookie("wc_login");
        assertEquals(current.toString(), selector.getValue());
        assertTrue(selector.isHttpOnly());
        assertTrue(selector.getSecure());
        assertTrue(selector.getMaxAge() > login.getCookie(SessionCookieService.tokenName(current)).getMaxAge());
        var renewal = new MockHttpServletResponse();
        service.writeSessionCookie(renewal, current, "updated-token");
        assertEquals(1, renewal.getHeaders("Set-Cookie").size());
        assertEquals("updated-token", renewal.getCookie(SessionCookieService.tokenName(current)).getValue());
        var logout = new MockHttpServletResponse();
        service.endLogin(logout, login.getCookies());
        assertEquals("signed-out", logout.getCookie("wc_login").getValue());
        assertEquals(0, logout.getCookie(SessionCookieService.tokenName(current)).getMaxAge());
    }

    private static AppProperties properties() {
        return new AppProperties(
            new AppProperties.Auth("test-client-id", "test-jwt-secret-test-jwt-secret-32-bytes-long", 30, true),
            new AppProperties.Cors(Collections.emptyList()),
            null,
            new AppProperties.ChatGptActions("", "test@example.com", "https://test.example", "test-file-signing-secret-32-bytes-long"),
            new AppProperties.Push(false, "", "", "mailto:test@example.com", ""),
            new AppProperties.WeeklySummary(false, "", "", "", "")
        );
    }
}
