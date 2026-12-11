package com.triageiq.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.common.TriageException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class AuthControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtEncoder jwtEncoder = mock(JwtEncoder.class);
    private final AuthWorkflowService authWorkflowService = mock(AuthWorkflowService.class);
    private final User user = mock(User.class);

    @Test
    void loginRequiresTenantSlugAndSignsTenantScopedToken() {
        when(user.email()).thenReturn("agent@company.test");
        when(user.id()).thenReturn(java.util.UUID.randomUUID());
        when(user.tenantId()).thenReturn(java.util.UUID.randomUUID());
        when(user.role()).thenReturn("AGENT");
        when(user.passwordHash()).thenReturn("hash");
        when(users.findActiveByTenantSlugAndEmail("acme", "agent@company.test"))
                .thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "hash")).thenReturn(true);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class)))
                .thenReturn(Jwt.withTokenValue("signed-token")
                        .header("alg", "HS256")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .build());

        AuthController controller =
                new AuthController(users, passwordEncoder, jwtEncoder, false,
                        authWorkflowService);
        AuthController.LoginResponse response = controller.login(
                new AuthController.LoginRequest(" Acme ", "agent@company.test", "password"));

        assertThat(response.accessToken()).isEqualTo("signed-token");
        verify(users).findActiveByTenantSlugAndEmail("acme", "agent@company.test");
    }

    @Test
    void blocksSeedDemoAccountsUnlessExplicitlyEnabled() {
        when(users.findActiveByTenantSlugAndEmail("acme", "client@acme.test"))
                .thenReturn(Optional.of(user));
        when(user.email()).thenReturn("client@acme.test");

        AuthController controller =
                new AuthController(users, passwordEncoder, jwtEncoder, false,
                        authWorkflowService);

        assertThatThrownBy(() -> controller.login(
                        new AuthController.LoginRequest("acme", "client@acme.test", "password")))
                .isInstanceOf(TriageException.class);
    }
}
