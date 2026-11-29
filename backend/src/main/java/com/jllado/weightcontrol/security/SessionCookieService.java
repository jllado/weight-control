package com.jllado.weightcontrol.security;

import com.jllado.weightcontrol.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
public class SessionCookieService {

    static final String SELECTOR = "wc_login";
    static final String SIGNED_OUT = "signed-out";
    static final String TOKEN_PREFIX = "wc_session_";
    private final AppProperties properties;

    public SessionCookieService(AppProperties properties) {
        this.properties = properties;
    }

    static String tokenName(UUID loginId) {
        return loginId == null ? SessionAuthenticationFilter.COOKIE_NAME : TOKEN_PREFIX + loginId;
    }

    public void startLogin(HttpServletResponse response, Cookie[] previous, UUID loginId, String token) {
        retireTokens(response, previous);
        writeSelector(response, loginId.toString());
        writeSessionCookie(response, loginId, token);
    }

    public void writeSessionCookie(HttpServletResponse response, UUID loginId, String token) {
        write(response, tokenName(loginId), token, properties.auth().jwtExpiration());
    }

    public void endLogin(HttpServletResponse response, Cookie[] previous) {
        retireTokens(response, previous);
        writeSelector(response, SIGNED_OUT);
    }

    private void retireTokens(HttpServletResponse response, Cookie[] previous) {
        write(response, SessionAuthenticationFilter.COOKIE_NAME, "", Duration.ZERO);
        if (previous == null) return;
        for (Cookie cookie : previous) {
            if (cookie.getName().startsWith(TOKEN_PREFIX)) write(response, cookie.getName(), "", Duration.ZERO);
        }
    }

    private void writeSelector(HttpServletResponse response, String value) {
        // A previous token can survive a late response for at most one token lifetime.
        write(response, SELECTOR, value, properties.auth().jwtExpiration().multipliedBy(2));
    }

    private void write(HttpServletResponse response, String name, String value, Duration lifetime) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
            .httpOnly(true).secure(properties.auth().secureCookie()).sameSite("Lax").path("/").maxAge(lifetime).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
