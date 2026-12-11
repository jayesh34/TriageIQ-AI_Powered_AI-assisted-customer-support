package com.triageiq.security;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class SecurityContext {
    public UUID tenantId(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Authentication is required");
        }
        Object token = authentication.getPrincipal();
        if (token instanceof Jwt jwt) {
            String tenantId = jwt.getClaimAsString("tenant_id");
            if (tenantId == null) {
                throw new IllegalStateException("JWT tenant_id claim is required");
            }
            return UUID.fromString(tenantId);
        }
        throw new IllegalStateException("JWT authentication is required");
    }

    public UUID userId(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Authentication is required");
        }
        Object token = authentication.getPrincipal();
        if (token instanceof Jwt jwt) {
            String userId = jwt.getClaimAsString("user_id");
            if (userId == null) {
                userId = jwt.getSubject();
            }
            return UUID.fromString(userId);
        }
        throw new IllegalStateException("JWT authentication is required");
    }
}
