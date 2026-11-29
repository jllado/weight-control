package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.api.dto.AuthDtos.AuthUserResponse;
import com.jllado.weightcontrol.api.dto.AuthDtos.InvitationRequest;
import com.jllado.weightcontrol.api.dto.AuthDtos.InvitationResponse;
import com.jllado.weightcontrol.api.dto.AuthDtos.PreferencesRequest;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.service.BetaAccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class BetaAccessController {
    private final BetaAccessService access;

    public BetaAccessController(BetaAccessService access) {
        this.access = access;
    }

    @PatchMapping("/api/account/preferences")
    public AuthUserResponse updatePreferences(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody PreferencesRequest request) {
        return access.updatePreferences(user, request);
    }

    @GetMapping("/api/admin/beta/invitations")
    public List<InvitationResponse> invitations() {
        return access.invitations();
    }

    @PostMapping("/api/admin/beta/invitations")
    public InvitationResponse invite(@AuthenticationPrincipal AuthenticatedUser owner, @Valid @RequestBody InvitationRequest request) {
        return access.invite(owner.getUserId(), request.email());
    }

    @DeleteMapping("/api/admin/beta/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable long id) {
        access.revoke(id);
    }
}
