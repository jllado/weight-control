package com.jllado.weightcontrol.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.security.JwtSessionService;
import com.jllado.weightcontrol.security.SessionCookieService;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import jakarta.transaction.Transactional;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    static final String OWNER_EMAIL = "jllado@gmail.com";
    private static final int TYPICAL_CALORIES_SATURDAY = 2983;
    private static final int TYPICAL_CALORIES_SUNDAY = 2983;
    private static final int TYPICAL_CALORIES_MONDAY = 1853;
    private static final int TYPICAL_CALORIES_TUESDAY = 1853;
    private static final int TYPICAL_CALORIES_WEDNESDAY = 1853;
    private static final int TYPICAL_CALORIES_THURSDAY = 1853;
    private static final int TYPICAL_CALORIES_FRIDAY = 1122;
    private static final int WEEKLY_AVERAGE_CALORIE_MAXIMUM = 2500;
    private static final int CALORIE_SHORTCUT_ON_PLAN = 1850;
    private static final int CALORIE_SHORTCUT_FLEXIBLE = 3000;
    private static final int CALORIE_SHORTCUT_OFF_PLAN = 4000;
    private static final int CALORIE_SHORTCUT_BINGE = 5000;

    private final UserRepository userRepository;
    private final JwtSessionService jwtSessionService;
    private final SessionCookieService sessionCookieService;
    private final GoogleIdTokenVerifier verifier;
    private final RoutineService routineService;

    public AuthService(UserRepository userRepository, JwtSessionService jwtSessionService, SessionCookieService sessionCookieService,
                       GoogleIdTokenVerifier verifier, RoutineService routineService) {
        this.userRepository = userRepository;
        this.jwtSessionService = jwtSessionService;
        this.sessionCookieService = sessionCookieService;
        this.verifier = verifier;
        this.routineService = routineService;
    }

    @Transactional
    public User loginWithGoogle(String credential, String language, Cookie[] previousCookies, HttpServletResponse response) {
        GoogleIdToken idToken;
        try {
            idToken = verifier.verify(credential);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            throw new BadRequestException("Failed to verify Google token");
        }
        if (idToken == null) {
            throw new BadRequestException("Invalid Google token");
        }

        GoogleIdToken.Payload payload = idToken.getPayload();
        String googleSub = payload.getSubject();
        if (!Boolean.TRUE.equals(payload.getEmailVerified()) || payload.getEmail() == null || googleSub == null || googleSub.isBlank()) {
            throw new AccessDeniedException("A verified Google account is required");
        }
        String email = payload.getEmail().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailForUpdate(email).orElseGet(() -> {
            if (OWNER_EMAIL.equals(email)) return newOwner();
            throw accessDenied();
        });
        if (user.getAccessRole() == null || user.isAccessRevoked()) throw accessDenied();
        if (user.getGoogleSub() != null && !user.getGoogleSub().equals(googleSub)) throw accessDenied();
        if (user.getGoogleSub() == null && user.getAccessRole() == AccessRole.TESTER && language != null) {
            user.setLanguage(language);
        }
        user.setGoogleSub(googleSub);
        user.setDisplayName((String) payload.get("name"));
        boolean newOwner = user.getId() == null;
        user = userRepository.save(user);
        if (newOwner) routineService.initializeMeasurementRoutines(user);

        UUID loginId = UUID.randomUUID();
        String token = jwtSessionService.createToken(new AuthenticatedUser(user.getId(), user.getEmail(), user.getSessionVersion(), loginId));
        sessionCookieService.startLogin(response, previousCookies, loginId, token);
        return user;
    }

    private static AccessDeniedException accessDenied() {
        return new AccessDeniedException("This Google account does not have access");
    }

    private User newOwner() {
        User owner = new User();
        owner.setEmail(OWNER_EMAIL);
        owner.setAccessRole(AccessRole.OWNER);
        owner.setOnboardingComplete(true);
        owner.setDashboardAnchorDate(LocalDate.now(DateTimes.USER_ZONE));
        owner.setWeeklyAverageCalorieMaximum(WEEKLY_AVERAGE_CALORIE_MAXIMUM);
        owner.setTypicalCaloriesSaturday(TYPICAL_CALORIES_SATURDAY);
        owner.setTypicalCaloriesSunday(TYPICAL_CALORIES_SUNDAY);
        owner.setTypicalCaloriesMonday(TYPICAL_CALORIES_MONDAY);
        owner.setTypicalCaloriesTuesday(TYPICAL_CALORIES_TUESDAY);
        owner.setTypicalCaloriesWednesday(TYPICAL_CALORIES_WEDNESDAY);
        owner.setTypicalCaloriesThursday(TYPICAL_CALORIES_THURSDAY);
        owner.setTypicalCaloriesFriday(TYPICAL_CALORIES_FRIDAY);
        owner.setCalorieShortcutOnPlan(CALORIE_SHORTCUT_ON_PLAN);
        owner.setCalorieShortcutFlexible(CALORIE_SHORTCUT_FLEXIBLE);
        owner.setCalorieShortcutOffPlan(CALORIE_SHORTCUT_OFF_PLAN);
        owner.setCalorieShortcutBinge(CALORIE_SHORTCUT_BINGE);
        return owner;
    }

    @Transactional
    public void logout(AuthenticatedUser principal, Cookie[] previousCookies, HttpServletResponse response) {
        if (principal != null) {
            userRepository.findByIdForUpdate(principal.getUserId())
                .filter(user -> user.getAccessRole() == AccessRole.TESTER && user.getSessionVersion() == principal.getSessionVersion())
                .ifPresent(user -> user.setSessionVersion(user.getSessionVersion() + 1));
        }
        sessionCookieService.endLogin(response, previousCookies);
    }
}
