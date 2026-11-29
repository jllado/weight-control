package com.jllado.weightcontrol.security;

import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    public static final String COOKIE_NAME = "wc_session";

    private final JwtSessionService jwtSessionService;
    private final SessionCookieService sessionCookieService;
    private final UserRepository users;

    public SessionAuthenticationFilter(JwtSessionService jwtSessionService, SessionCookieService sessionCookieService, UserRepository users) {
        this.users = users;
        this.jwtSessionService = jwtSessionService;
        this.sessionCookieService = sessionCookieService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        AuthenticatedUser principal = browserSession(request.getCookies());
        if (principal != null) {
            users.sessionRole(principal.getUserId(), principal.getEmail(), principal.getSessionVersion())
                .ifPresent(role -> authenticate(principal, role, request, response));
        }
        filterChain.doFilter(request, response);
    }

    private AuthenticatedUser parseSession(String token) {
        try {
            return jwtSessionService.parse(token).user();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    private void authenticate(AuthenticatedUser principal, AccessRole role, HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            principal, null, AuthorityUtils.createAuthorityList("ROLE_" + role.name())
        ));
        String path = request.getRequestURI();
        boolean closingAccount = path.equals("/api/beta/account") && request.getMethod().equals("DELETE");
        if (path.startsWith("/api/") && !closingAccount && !path.equals("/api/auth/logout") && !path.startsWith("/api/chatgpt-files/")) {
            sessionCookieService.writeSessionCookie(response, principal.getLoginId(), jwtSessionService.createToken(principal));
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return request.getMethod().equals("OPTIONS") || path.equals("/api/auth/google") || path.equals("/api/version")
            || path.startsWith("/api/chatgpt-actions/") || path.equals("/api/push/release-notification");
    }

    private AuthenticatedUser browserSession(Cookie[] cookies) {
        if (cookies == null) return null;
        String selector = null;
        for (Cookie cookie : cookies) {
            if (cookie.getName().equals(SessionCookieService.SELECTOR)) selector = cookie.getValue();
        }
        if (SessionCookieService.SIGNED_OUT.equals(selector)) return null;
        String selectedName = selector == null ? null : SessionCookieService.TOKEN_PREFIX + selector;
        AuthenticatedUser candidate = null;
        for (Cookie cookie : cookies) {
            String name = cookie.getName();
            if (!name.equals(COOKIE_NAME) && !name.startsWith(SessionCookieService.TOKEN_PREFIX)) continue;
            if (selectedName != null && !name.equals(selectedName)) continue;
            var session = parseSession(cookie.getValue());
            if (session == null || !name.equals(SessionCookieService.tokenName(session.getLoginId()))) continue;
            // A naturally expired selector permits a single rolling or legacy session.
            if (candidate != null) return null;
            candidate = session;
        }
        return candidate;
    }
}
