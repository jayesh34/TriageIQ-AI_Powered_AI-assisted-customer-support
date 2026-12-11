package com.triageiq.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.BadJwtException;

@ExtendWith(MockitoExtension.class)
class SecurityConfigTest {
    private static final String SECRET = "a-secret-that-is-at-least-32-bytes-long";

    @Mock
    private UserRepository users;

    private JwtDecoder decoder;
    private JwtEncoder encoder;
    private UUID userId;
    private UUID tenantId;
    private User user;

    @BeforeEach
    void setUp() {
        SecurityConfig config = new SecurityConfig();
        decoder = config.jwtDecoder(SECRET, users);
        encoder = config.jwtEncoder(SECRET);
        tenantId = UUID.randomUUID();
        user = new User(tenantId, "agent@example.com", "hash", "Agent", "AGENT");
        userId = user.id();
    }

    @Test
    void acceptsTokenForEnabledUserWithMatchingRoleAndVersion() {
        user.setPasswordHash("new-hash");
        when(users.findEnabledByTenantIdAndId(tenantId, userId))
                .thenReturn(Optional.of(user));

        assertThat(decoder.decode(token("AGENT", user.tokenVersion()))).isNotNull();
    }

    @Test
    void rejectsTokenWhenAccountHasBeenDisabled() {
        when(users.findEnabledByTenantIdAndId(tenantId, userId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> decoder.decode(token("AGENT", 0)))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void rejectsOldTokenAfterAccountIsReactivated() {
        user.setActive(false);
        user.setActive(true);
        when(users.findEnabledByTenantIdAndId(tenantId, userId))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> decoder.decode(token("AGENT", 0)))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void rejectsTokenWhenRoleOrPasswordVersionHasChanged() {
        user.setRole("LEAD");
        when(users.findEnabledByTenantIdAndId(tenantId, userId))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> decoder.decode(token("AGENT", 0)))
                .isInstanceOf(BadJwtException.class);

        user.setRole("AGENT");
        assertThat(user.tokenVersion()).isEqualTo(2);
        assertThatThrownBy(() -> decoder.decode(token("AGENT", 0)))
                .isInstanceOf(BadJwtException.class);

        user.setPasswordHash("reset-hash");
        assertThat(user.tokenVersion()).isEqualTo(3);
        assertThatThrownBy(() -> decoder.decode(token("AGENT", 2)))
                .isInstanceOf(BadJwtException.class);
    }

    private String token(String role, int tokenVersion) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("triageiq")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .subject(userId.toString())
                .claim("user_id", userId.toString())
                .claim("tenant_id", tenantId.toString())
                .claim("roles", List.of(role))
                .claim("token_version", tokenVersion)
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
