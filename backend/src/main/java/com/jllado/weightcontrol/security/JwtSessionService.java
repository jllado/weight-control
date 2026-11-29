package com.jllado.weightcontrol.security;

import com.jllado.weightcontrol.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class JwtSessionService {

    private final SecretKey secretKey;
    private final AppProperties properties;
    private final Clock clock;

    @Autowired
    public JwtSessionService(AppProperties properties) {
        this(properties, Clock.systemUTC());
    }

    JwtSessionService(AppProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.secretKey = Keys.hmacShaKeyFor(properties.auth().jwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(AuthenticatedUser user) {
        Instant now = clock.instant();
        var builder = Jwts.builder()
            .subject(Long.toString(user.getUserId()))
            .claim("email", user.getEmail())
            .claim("sessionVersion", user.getSessionVersion())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(properties.auth().jwtExpiration())))
            .signWith(secretKey);
        if (user.getLoginId() != null) builder.claim("loginId", user.getLoginId().toString());
        return builder.compact();
    }

    public AuthenticatedSession parse(String token) {
        Claims claims = Jwts.parser().verifyWith(secretKey).clock(() -> Date.from(clock.instant())).build()
            .parseSignedClaims(token).getPayload();
        Number version = claims.get("sessionVersion", Number.class);
        String loginId = claims.get("loginId", String.class);
        return new AuthenticatedSession(
            new AuthenticatedUser(Long.parseLong(claims.getSubject()), claims.get("email", String.class), version == null ? 0 : version.longValue(),
                loginId == null ? null : UUID.fromString(loginId)),
            claims.getExpiration().toInstant()
        );
    }
}
