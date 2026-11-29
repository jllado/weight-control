package com.jllado.weightcontrol.api.dto;

import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record GoogleLoginRequest(@NotBlank String credential, @Pattern(regexp = "en|es") String language) {
    }

    public record AuthUserResponse(String email, String displayName, boolean authenticated, AccessRole accessRole,
                                   String language, boolean onboardingComplete) {
        public static AuthUserResponse from(User user) {
            return new AuthUserResponse(user.getEmail(), user.getDisplayName(), true, user.getAccessRole(),
                user.getLanguage(), user.isOnboardingComplete());
        }
    }

    public record PreferencesRequest(@Pattern(regexp = "en|es") String language, Boolean onboardingComplete) {}

    public record InvitationRequest(@NotBlank @Email @Size(max = 255) String email) {}

    public record InvitationResponse(long id, String email, String status) {
        public static InvitationResponse from(User tester) {
            String status = tester.isAccessRevoked() ? "REVOKED" : tester.getGoogleSub() == null ? "INVITED" : "ACTIVE";
            return new InvitationResponse(tester.getId(), tester.getEmail(), status);
        }
    }
}
