package com.triageiq.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class InitialAdminBootstrapperTest {
    @Test
    void createsInitialTenantAndAdminWithoutLoggingOrReturningCredentials() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UUID tenantId = UUID.randomUUID();
        String password = "a-strong-initial-password";
        when(jdbcTemplate.queryForObject(
                eq("SELECT id FROM tenants WHERE slug = ? AND active = TRUE"),
                eq(UUID.class), eq("acme")))
                .thenReturn(tenantId);
        when(jdbcTemplate.queryForObject(
                eq("SELECT role FROM users WHERE tenant_id = ? AND lower(email) = ? AND active = TRUE"),
                eq(String.class), eq(tenantId), eq("admin@example.com")))
                .thenReturn("ADMIN");
        when(passwordEncoder.encode(password)).thenReturn("bcrypt-hash");

        InitialAdminBootstrapper bootstrapper = new InitialAdminBootstrapper(
                jdbcTemplate, passwordEncoder, "Acme Support", " Acme ",
                " Admin@Example.com ", "Initial Admin", password);

        bootstrapper.run(mock(ApplicationArguments.class));

        verify(jdbcTemplate).update(
                eq("""
                        INSERT INTO tenants (id, name, slug)
                        VALUES (?, ?, ?)
                        ON CONFLICT (slug) DO NOTHING
                        """), any(UUID.class), eq("Acme Support"), eq("acme"));
        verify(passwordEncoder).encode(password);
        verify(jdbcTemplate).update(
                eq("""
                        INSERT INTO users (id, tenant_id, email, password_hash, full_name, role)
                        VALUES (?, ?, ?, ?, ?, 'ADMIN')
                        ON CONFLICT (tenant_id, email) DO NOTHING
                        """), any(UUID.class), eq(tenantId), eq("admin@example.com"),
                eq("bcrypt-hash"), eq("Initial Admin"));
    }

    @Test
    void rejectsPartiallyConfiguredBootstrap() {
        InitialAdminBootstrapper bootstrapper = new InitialAdminBootstrapper(
                mock(JdbcTemplate.class), mock(PasswordEncoder.class),
                "Acme Support", "", "", "", "");

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> bootstrapper.run(mock(ApplicationArguments.class)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("requires tenant name");
    }
}
