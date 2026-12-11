package com.triageiq.integration;

import com.triageiq.common.TriageException;
import com.triageiq.pii.AesGcmEncryptor;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookIntegrationService {
    private static final long ALLOWED_CLOCK_SKEW_SECONDS = 300;
    private final JdbcTemplate jdbcTemplate;
    private final AesGcmEncryptor encryptor;
    private final SecureRandom secureRandom = new SecureRandom();

    public WebhookIntegrationService(JdbcTemplate jdbcTemplate, AesGcmEncryptor encryptor) {
        this.jdbcTemplate = jdbcTemplate;
        this.encryptor = encryptor;
    }

    @Transactional
    public CreatedIntegration create(UUID tenantId, UUID actorId, Source source,
                                     String displayName) {
        if (jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM webhook_integrations
                    WHERE tenant_id = ? AND source = ?
                )
                """, Boolean.class, tenantId, source.name())) {
            throw new TriageException(
                    HttpStatus.CONFLICT, "An integration for this source already exists",
                    "/problems/integration-already-exists");
        }
        UUID integrationId = UUID.randomUUID();
        String secret = newSecret();
        jdbcTemplate.update("""
                INSERT INTO webhook_integrations
                    (id, tenant_id, source, display_name, secret_encrypted, created_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """, integrationId, tenantId, source.name(), displayName.trim(),
                encryptor.encrypt(secret), actorId);
        return new CreatedIntegration(integrationId, source, displayName.trim(),
                endpoint(source), secret, true, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<IntegrationSummary> list(UUID tenantId) {
        return jdbcTemplate.query("""
                SELECT id, source, display_name, active, created_at
                FROM webhook_integrations
                WHERE tenant_id = ?
                ORDER BY created_at DESC
                """, (result, row) -> new IntegrationSummary(
                result.getObject("id", UUID.class),
                Source.valueOf(result.getString("source")),
                result.getString("display_name"),
                endpoint(Source.valueOf(result.getString("source"))),
                result.getBoolean("active"),
                result.getTimestamp("created_at").toInstant()), tenantId);
    }

    @Transactional
    public CreatedIntegration rotate(UUID tenantId, UUID integrationId) {
        List<IntegrationIdentity> integrations = jdbcTemplate.query("""
                SELECT source, display_name, active FROM webhook_integrations
                WHERE tenant_id = ? AND id = ?
                """, (result, row) -> new IntegrationIdentity(
                Source.valueOf(result.getString("source")),
                result.getString("display_name"),
                result.getBoolean("active")),
                tenantId, integrationId);
        if (integrations.isEmpty()) {
            throw new TriageException(
                    HttpStatus.NOT_FOUND, "Integration not found", "/problems/integration-not-found");
        }
        String secret = newSecret();
        jdbcTemplate.update("""
                UPDATE webhook_integrations SET secret_encrypted = ?
                WHERE tenant_id = ? AND id = ?
                """, encryptor.encrypt(secret), tenantId, integrationId);
        IntegrationIdentity integration = integrations.get(0);
        return new CreatedIntegration(integrationId, integration.source(),
                integration.displayName(), endpoint(integration.source()), secret,
                integration.active(), Instant.now());
    }

    @Transactional
    public IntegrationSummary setActive(UUID tenantId, UUID integrationId, boolean active) {
        int updated = jdbcTemplate.update("""
                UPDATE webhook_integrations SET active = ?
                WHERE tenant_id = ? AND id = ?
                """, active, tenantId, integrationId);
        if (updated != 1) {
            throw new TriageException(
                    HttpStatus.NOT_FOUND, "Integration not found", "/problems/integration-not-found");
        }
        return list(tenantId).stream()
                .filter(integration -> integration.id().equals(integrationId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Updated integration disappeared"));
    }

    public VerifiedIntegration verify(String workspaceSlug, Source source, String timestamp,
                                      String eventId, String signature, byte[] body) {
        long signedAt;
        try {
            signedAt = Long.parseLong(timestamp);
        } catch (NumberFormatException exception) {
            throw unauthorized();
        }
        long now = Instant.now().getEpochSecond();
        if (signedAt < now - ALLOWED_CLOCK_SKEW_SECONDS
                || signedAt > now + ALLOWED_CLOCK_SKEW_SECONDS
                || eventId == null || eventId.isBlank() || eventId.length() > 255) {
            throw unauthorized();
        }
        List<IntegrationSecret> integrations = jdbcTemplate.query("""
                SELECT i.id, i.tenant_id, i.secret_encrypted, i.created_by
                FROM webhook_integrations i
                JOIN tenants t ON t.id = i.tenant_id
                WHERE t.slug = ? AND t.active = TRUE
                  AND i.source = ? AND i.active = TRUE
                """, (result, row) -> new IntegrationSecret(
                result.getObject("id", UUID.class),
                result.getObject("tenant_id", UUID.class),
                result.getBytes("secret_encrypted"),
                result.getObject("created_by", UUID.class)),
                workspaceSlug, source.name());
        if (integrations.isEmpty()) {
            throw unauthorized();
        }
        IntegrationSecret integration = integrations.get(0);
        String secret = encryptor.decrypt(integration.secretEncrypted());
        String expected = sign(secret, timestamp, eventId, body);
        if (signature == null || !signature.matches("(?i)[0-9a-f]{64}")
                || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII),
                signature.toLowerCase(java.util.Locale.ROOT)
                        .getBytes(StandardCharsets.US_ASCII))) {
            throw unauthorized();
        }
        return new VerifiedIntegration(integration.id(), integration.tenantId(),
                integration.createdBy(), source);
    }

    public static String sign(String secret, String timestamp, String eventId, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(timestamp.getBytes(StandardCharsets.US_ASCII));
            mac.update((byte) '.');
            mac.update(eventId.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '.');
            mac.update(body);
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to create webhook signature", exception);
        }
    }

    private String newSecret() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String endpoint(Source source) {
        return "/api/integrations/{workspaceSlug}/" + source.name().toLowerCase();
    }

    private TriageException unauthorized() {
        return new TriageException(
                HttpStatus.UNAUTHORIZED, "Invalid webhook authentication",
                "/problems/invalid-webhook-authentication");
    }

    private record IntegrationSecret(UUID id, UUID tenantId, byte[] secretEncrypted,
                                     UUID createdBy) {}
    private record IntegrationIdentity(Source source, String displayName, boolean active) {}

    public enum Source {
        EMAIL,
        CRM
    }

    public record VerifiedIntegration(UUID integrationId, UUID tenantId, UUID createdBy,
                                      Source source) {}

    public record CreatedIntegration(UUID id, Source source, String displayName,
                                     String endpoint, String secret, boolean active,
                                     Instant createdAt) {}

    public record IntegrationSummary(UUID id, Source source, String displayName,
                                     String endpoint, boolean active, Instant createdAt) {}
}
