package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.AuthDtos.AuthUserResponse;
import com.jllado.weightcontrol.api.dto.AuthDtos.InvitationResponse;
import com.jllado.weightcontrol.api.dto.AuthDtos.PreferencesRequest;
import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import java.util.List;
import java.util.Locale;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BetaAccessService {
    private final UserRepository users;

    public BetaAccessService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> invitations() {
        return users.findByAccessRoleOrderByEmail(AccessRole.TESTER).stream().map(InvitationResponse::from).toList();
    }

    @Transactional
    public InvitationResponse invite(long ownerId, String requestedEmail) {
        // Serialize invitations so concurrent requests for the same new address create one membership.
        users.findByIdForUpdate(ownerId).orElseThrow();
        String email = requestedEmail.toLowerCase(Locale.ROOT);
        if (AuthService.OWNER_EMAIL.equals(email)) throw new BadRequestException("The owner already has access");
        User tester = users.findByEmailForUpdate(email).orElseGet(() -> {
            User invited = new User();
            invited.setAccessRole(AccessRole.TESTER);
            invited.setEmail(email);
            return invited;
        });
        if (tester.getAccessRole() != AccessRole.TESTER) throw new BadRequestException("Account cannot be invited");
        tester.setAccessRevoked(false);
        return InvitationResponse.from(users.save(tester));
    }

    @Transactional
    public void revoke(long id) {
        User tester = users.findByIdForUpdate(id).filter(user -> user.getAccessRole() == AccessRole.TESTER)
            .orElseThrow(() -> new NotFoundException("Invitation not found"));
        if (!tester.isAccessRevoked()) {
            tester.setAccessRevoked(true);
            tester.setSessionVersion(tester.getSessionVersion() + 1);
        }
    }

    @Transactional
    public AuthUserResponse updatePreferences(AuthenticatedUser principal, PreferencesRequest request) {
        User user = users.findByIdForUpdate(principal.getUserId())
            .filter(account -> !account.isAccessRevoked() && account.getSessionVersion() == principal.getSessionVersion())
            .orElseThrow(() -> new AccessDeniedException("Account access required"));
        if (request.language() != null) user.setLanguage(request.language());
        if (request.onboardingComplete() != null) user.setOnboardingComplete(request.onboardingComplete());
        return AuthUserResponse.from(user);
    }
}
