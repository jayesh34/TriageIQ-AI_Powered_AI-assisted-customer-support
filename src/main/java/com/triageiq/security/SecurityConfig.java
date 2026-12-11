package com.triageiq.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${triageiq.jwt.secret}") String secret,
                          UserRepository users) {
        byte[] keyBytes = validatedJwtSecret(secret);
        SecretKeySpec key = new SecretKeySpec(
                keyBytes, "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("triageiq"),
                currentUserValidator(users)));
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> currentUserValidator(UserRepository users) {
        return jwt -> {
            String userIdClaim = jwt.getClaimAsString("user_id");
            String tenantIdClaim = jwt.getClaimAsString("tenant_id");
            if (userIdClaim == null || tenantIdClaim == null) {
                return invalidToken();
            }

            UUID userId;
            UUID tenantId;
            try {
                userId = UUID.fromString(userIdClaim);
                tenantId = UUID.fromString(tenantIdClaim);
            } catch (IllegalArgumentException ex) {
                return invalidToken();
            }

            User user = users.findEnabledByTenantIdAndId(tenantId, userId).orElse(null);
            if (user == null
                    || !List.of(user.role()).equals(jwt.getClaimAsStringList("roles"))
                    || tokenVersion(jwt) != user.tokenVersion()) {
                return invalidToken();
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    private int tokenVersion(Jwt jwt) {
        Object claim = jwt.getClaims().get("token_version");
        return claim instanceof Number number ? number.intValue() : 0;
    }

    private OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "The account is no longer active.", null));
    }

    @Bean
    JwtEncoder jwtEncoder(@Value("${triageiq.jwt.secret}") String secret) {
        byte[] keyBytes = validatedJwtSecret(secret);
        JWKSource<SecurityContext> source = new ImmutableSecret<>(
                keyBytes);
        return new NimbusJwtEncoder(source);
    }

    private byte[] validatedJwtSecret(String secret) {
        byte[] keyBytes = secret == null
                ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "TRIAGEIQ_JWT_SECRET must contain at least 32 UTF-8 bytes");
        }
        return keyBytes;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter converter = new JwtGrantedAuthoritiesConverter();
        converter.setAuthoritiesClaimName("roles");
        converter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(converter);
        return authenticationConverter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            JwtDecoder jwtDecoder,
                                            JwtAuthenticationConverter converter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/auth/login", "/api/auth/workspaces",
                                "/actuator/health",
                                "/api/auth/signup/**", "/api/auth/verify-email",
                                "/api/auth/resend-verification", "/api/auth/forgot-password",
                                "/api/auth/resend-company-verification",
                                "/api/auth/reset-password", "/api/auth/accept-invitation",
                                "/api/integrations/**",
                                "/signup", "/signup/**", "/verify-email",
                                "/accept-invitation", "/reset-password",
                                "/", "/index.html", "/app.js", "/styles.css",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/actuator/prometheus").hasRole("AUDITOR")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resource -> resource
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(converter)));
        return http.build();
    }
}
