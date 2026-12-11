package com.triageiq.security;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class InitialAdminBootstrapper implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final String tenantName;
    private final String tenantSlug;
    private final String adminEmail;
    private final String adminName;
    private final String adminPassword;

    public InitialAdminBootstrapper(
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder,
            @Value("${triageiq.bootstrap.tenant-name:}") String tenantName,
            @Value("${triageiq.bootstrap.tenant-slug:}") String tenantSlug,
            @Value("${triageiq.bootstrap.admin-email:}") String adminEmail,
            @Value("${triageiq.bootstrap.admin-name:}") String adminName,
            @Value("${triageiq.bootstrap.admin-password:}") String adminPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.tenantName = tenantName;
        this.tenantSlug = tenantSlug;
        this.adminEmail = adminEmail;
        this.adminName = adminName;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean configured = hasValue(tenantName) || hasValue(tenantSlug)
                || hasValue(adminEmail) || hasValue(adminName) || hasValue(adminPassword);
        if (!configured) {
            return;
        }
        if (!hasValue(tenantName) || !hasValue(tenantSlug) || !hasValue(adminEmail)
                || !hasValue(adminName) || !hasValue(adminPassword)) {
            throw new IllegalStateException(
                    "Initial admin bootstrap requires tenant name, tenant slug, admin email, "
                            + "admin name, and admin password");
        }

        String normalizedSlug = tenantSlug.trim().toLowerCase(Locale.ROOT);
        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (!normalizedSlug.matches("[a-z0-9](?:[a-z0-9-]{0,98}[a-z0-9])?")) {
            throw new IllegalStateException("Bootstrap tenant slug has an invalid format");
        }
        if (!normalizedEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalStateException("Bootstrap admin email has an invalid format");
        }
        int passwordBytes = adminPassword.getBytes(StandardCharsets.UTF_8).length;
        if (passwordBytes < 12 || passwordBytes > 72) {
            throw new IllegalStateException(
                    "Bootstrap admin password must contain 12 to 72 UTF-8 bytes");
        }

        jdbcTemplate.update("""
                INSERT INTO tenants (id, name, slug)
                VALUES (?, ?, ?)
                ON CONFLICT (slug) DO NOTHING
                """, UUID.randomUUID(), tenantName.trim(), normalizedSlug);
        UUID tenantId = jdbcTemplate.queryForObject(
                "SELECT id FROM tenants WHERE slug = ? AND active = TRUE",
                UUID.class, normalizedSlug);
        jdbcTemplate.update("""
                INSERT INTO users (id, tenant_id, email, password_hash, full_name, role)
                VALUES (?, ?, ?, ?, ?, 'ADMIN')
                ON CONFLICT (tenant_id, email) DO NOTHING
                """, UUID.randomUUID(), tenantId, normalizedEmail,
                passwordEncoder.encode(adminPassword), adminName.trim());

        String role = jdbcTemplate.queryForObject(
                "SELECT role FROM users WHERE tenant_id = ? AND lower(email) = ? AND active = TRUE",
                String.class, tenantId, normalizedEmail);
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new IllegalStateException(
                    "Bootstrap email already belongs to a non-admin user in this tenant");
        }
    }

    private boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }
}
