package com.jllado.weightcontrol.security;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class AuthenticatedUser implements Serializable {
    private final Long userId;
    private final String email;
    private final long sessionVersion;

    public AuthenticatedUser(Long userId, String email) {
        this(userId, email, 0);
    }
}
