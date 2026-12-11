package com.triageiq.security;

import com.triageiq.audit.AuditService;
import com.triageiq.common.TriageException;
import com.triageiq.ticket.SmtpReplySender;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthWorkflowService {
    private static final Duration VERIFY_EXPIRY = Duration.ofHours(24);
    private static final Duration RESET_EXPIRY = Duration.ofHours(1);
    private static final String INVALID_TOKEN_MESSAGE = "This link is invalid or has expired";
    private static final String SLUG_PATTERN = "[a-z0-9](?:[a-z0-9-]{0,98}[a-z0-9])?";

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SmtpReplySender mailSender;
    private final AuditService auditService;
    private final String publicBaseUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthWorkflowService(JdbcTemplate jdbcTemplate, UserRepository users,
                               PasswordEncoder passwordEncoder, SmtpReplySender mailSender,
                               AuditService auditService,
                               @Value("${triageiq.auth.public-base-url:http://localhost:8080}")
                               String publicBaseUrl) {
        this.jdbcTemplate = jdbcTemplate;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.auditService = auditService;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void signupCustomer(String workspaceSlug, String email, String fullName,
                               String password) {
        requireEmailDelivery();
        String slug = normalizeSlug(workspaceSlug);
        String normalizedEmail = normalizeEmail(email);
        validatePassword(password);
        List<UUID> tenantIds = jdbcTemplate.query(
                "SELECT id FROM tenants WHERE slug = ? AND active = TRUE",
                (result, row) -> result.getObject(1, UUID.class), slug);
        if (tenantIds.isEmpty()
                || users.existsByTenantIdAndEmailIgnoreCase(tenantIds.get(0), normalizedEmail)) {
            return;
        }

        User user = users.save(new User(tenantIds.get(0), normalizedEmail,
                passwordEncoder.encode(password), fullName.trim(), "CLIENT", false, false));
        issueUserToken(user, "VERIFY_EMAIL", VERIFY_EXPIRY, "/verify-email",
                "Verify your TriageIQ account");
    }

    public List<WorkspaceOption> searchWorkspaces(String query) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.length() < 2) {
            return List.of();
        }
        String search = normalized.toLowerCase(Locale.ROOT);
        return jdbcTemplate.query("""
                SELECT name, slug
                FROM tenants
                WHERE active = TRUE
                  AND (strpos(lower(name), ?) > 0 OR strpos(lower(slug), ?) > 0)
                ORDER BY lower(name), slug
                LIMIT 20
                """, (result, row) -> new WorkspaceOption(
                result.getString("name"), result.getString("slug")), search, search);
    }

    @Transactional
    public void signupCompany(String companyName, String workspaceSlug, String adminName,
                              String adminEmail, String adminPassword) {
        requireEmailDelivery();
        String name = companyName.trim();
        String slug = normalizeSlug(workspaceSlug);
        String email = normalizeEmail(adminEmail);
        validatePassword(adminPassword);
        if (name.isBlank() || name.length() > 255 || adminName.isBlank()
                || adminName.length() > 255) {
            throw invalidSignup();
        }
        if (jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM tenants WHERE slug = ?)", Boolean.class, slug)) {
            throw new TriageException(HttpStatus.CONFLICT, "Workspace slug is already in use",
                    "/problems/workspace-already-exists");
        }

        List<UUID> pending = jdbcTemplate.query("""
                SELECT id FROM company_signup_requests
                WHERE tenant_slug = ? AND lower(admin_email) = lower(?)
                """, (result, row) -> result.getObject(1, UUID.class), slug, email);
        UUID requestId;
        if (pending.isEmpty()) {
            requestId = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO company_signup_requests
                        (id, tenant_name, tenant_slug, admin_name, admin_email, admin_password_hash)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, requestId, name, slug, adminName.trim(), email,
                    passwordEncoder.encode(adminPassword));
        } else {
            requestId = pending.get(0);
            jdbcTemplate.update("""
                    UPDATE company_signup_requests
                    SET tenant_name = ?, admin_name = ?, admin_password_hash = ?
                    WHERE id = ?
                    """, name, adminName.trim(), passwordEncoder.encode(adminPassword), requestId);
        }
        issueCompanyVerification(requestId, email, name);
    }

    @Transactional
    public void resendCustomerVerification(String workspaceSlug, String email) {
        requireEmailDelivery();
        String slug = normalizeSlug(workspaceSlug);
        String normalizedEmail = normalizeEmail(email);
        List<UUID> matching = jdbcTemplate.query("""
                SELECT u.id
                FROM users u
                JOIN tenants t ON t.id = u.tenant_id
                WHERE t.slug = ? AND lower(u.email) = lower(?)
                  AND u.role = 'CLIENT' AND u.active = FALSE
                  AND u.email_verified = FALSE
                """, (result, row) -> result.getObject(1, UUID.class),
                slug, normalizedEmail);
        if (matching.isEmpty()) {
            return;
        }
        User user = users.findById(matching.get(0))
                .orElseThrow(() -> new IllegalStateException("Pending account disappeared"));
        issueUserToken(user, "VERIFY_EMAIL", VERIFY_EXPIRY, "/verify-email",
                "Verify your TriageIQ account");
    }

    @Transactional
    public void resendCompanyVerification(String workspaceSlug, String email) {
        requireEmailDelivery();
        String slug = normalizeSlug(workspaceSlug);
        String normalizedEmail = normalizeEmail(email);
        List<CompanySignup> signups = jdbcTemplate.query("""
                SELECT id, tenant_name FROM company_signup_requests
                WHERE tenant_slug = ? AND lower(admin_email) = lower(?)
                """, (result, row) -> new CompanySignup(
                result.getObject("id", UUID.class),
                result.getString("tenant_name")), slug, normalizedEmail);
        if (signups.isEmpty()) {
            return;
        }
        issueCompanyVerification(signups.get(0).id(), normalizedEmail,
                signups.get(0).tenantName());
    }

    @Transactional
    public void requestPasswordReset(String workspaceSlug, String email) {
        requireEmailDelivery();
        String slug = normalizeSlug(workspaceSlug);
        String normalizedEmail = normalizeEmail(email);
        List<UUID> matching = jdbcTemplate.query("""
                SELECT u.id
                FROM users u
                JOIN tenants t ON t.id = u.tenant_id
                WHERE t.slug = ? AND lower(u.email) = lower(?)
                  AND u.active = TRUE AND u.email_verified = TRUE
                """, (result, row) -> result.getObject(1, UUID.class),
                slug, normalizedEmail);
        if (matching.isEmpty()) {
            return;
        }
        User user = users.findById(matching.get(0))
                .orElseThrow(() -> new IllegalStateException("Account disappeared"));
        issueUserToken(user, "RESET_PASSWORD", RESET_EXPIRY, "/reset-password",
                "Reset your TriageIQ password");
    }

    @Transactional
    public void invite(UUID tenantId, User user) {
        requireEmailDelivery();
        if (!tenantId.equals(user.tenantId())
                || !List.of("AGENT", "LEAD").contains(user.role())) {
            throw new TriageException(
                    HttpStatus.FORBIDDEN, "Only tenant agent and lead accounts can be invited",
                    "/problems/user-role-not-invitable");
        }
        issueUserToken(user, "INVITATION", VERIFY_EXPIRY, "/accept-invitation",
                "You are invited to TriageIQ");
    }

    @Transactional
    public VerificationResult verifyEmail(String token) {
        TokenSubject subject = consumeToken(token, "VERIFY_EMAIL");
        if (subject.companySignupId() != null) {
            return createCompany(subject.companySignupId());
        }

        User user = users.findById(subject.userId())
                .orElseThrow(() -> invalidToken());
        user.verifyEmail();
        users.save(user);
        auditService.record(user.tenantId(), user.id(), null, "EMAIL_VERIFIED",
                java.util.Map.of("role", user.role()));
        return new VerificationResult("EMAIL_VERIFIED", null, user.email());
    }

    @Transactional
    public void acceptInvitation(String token, String password) {
        validatePassword(password);
        TokenSubject subject = consumeToken(token, "INVITATION");
        User user = users.findById(subject.userId()).orElseThrow(() -> invalidToken());
        if (!List.of("AGENT", "LEAD").contains(user.role())
                || user.active() || user.emailVerified()) {
            throw invalidToken();
        }
        user.setPasswordHash(passwordEncoder.encode(password));
        user.verifyEmail();
        users.save(user);
        auditService.record(user.tenantId(), user.id(), null, "USER_INVITATION_ACCEPTED",
                java.util.Map.of("role", user.role()));
    }

    @Transactional
    public void resetPassword(String token, String password) {
        validatePassword(password);
        TokenSubject subject = consumeToken(token, "RESET_PASSWORD");
        User user = users.findById(subject.userId()).orElseThrow(() -> invalidToken());
        if (!user.active() || !user.emailVerified()) {
            throw invalidToken();
        }
        user.setPasswordHash(passwordEncoder.encode(password));
        users.save(user);
        auditService.record(user.tenantId(), user.id(), null, "PASSWORD_RESET",
                java.util.Map.of("role", user.role()));
        jdbcTemplate.update("""
                UPDATE email_action_tokens
                SET consumed_at = now()
                WHERE user_id = ? AND consumed_at IS NULL
                """, user.id());
    }

    private VerificationResult createCompany(UUID requestId) {
        CompanySignup signup = jdbcTemplate.query("""
                SELECT tenant_name, tenant_slug, admin_name, admin_email, admin_password_hash
                FROM company_signup_requests WHERE id = ?
                """, result -> result.next()
                ? new CompanySignup(result.getString("tenant_name"),
                        result.getString("tenant_slug"), result.getString("admin_name"),
                        result.getString("admin_email"), result.getString("admin_password_hash"))
                : null, requestId);
        if (signup == null) {
            throw invalidToken();
        }
        if (jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM tenants WHERE slug = ?)",
                Boolean.class, signup.tenantSlug())) {
            throw new TriageException(HttpStatus.CONFLICT,
                    "Workspace slug was claimed before email verification",
                    "/problems/workspace-already-exists");
        }

        UUID tenantId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO tenants (id, name, slug) VALUES (?, ?, ?)
                """, tenantId, signup.tenantName(), signup.tenantSlug());
        UUID adminId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO users
                    (id, tenant_id, email, password_hash, full_name, role, active, email_verified)
                VALUES (?, ?, ?, ?, ?, 'ADMIN', TRUE, TRUE)
                """, adminId, tenantId, signup.adminEmail(), signup.adminPasswordHash(),
                signup.adminName());
        createDefaultRouting(tenantId);
        auditService.record(tenantId, adminId, null, "TENANT_CREATED",
                java.util.Map.of("workspaceSlug", signup.tenantSlug()));
        jdbcTemplate.update("DELETE FROM company_signup_requests WHERE id = ?", requestId);
        return new VerificationResult("WORKSPACE_CREATED", signup.tenantSlug(),
                signup.adminEmail());
    }

    private void createDefaultRouting(UUID tenantId) {
        for (String category : List.of(
                "PAYMENT", "SECURITY", "REFUND", "ACCOUNT", "TECHNICAL", "BILLING", "GENERAL")) {
            UUID teamId = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO teams (id, tenant_id, name, category)
                    VALUES (?, ?, ?, ?)
                    """, teamId, tenantId, category + " Support", category);
            jdbcTemplate.update("""
                    INSERT INTO routing_rules (id, tenant_id, category, team_id)
                    VALUES (?, ?, ?, ?)
                    """, UUID.randomUUID(), tenantId, category, teamId);
        }
    }

    private void issueUserToken(User user, String purpose, Duration expiry,
                                String path, String subject) {
        jdbcTemplate.update("""
                UPDATE email_action_tokens SET consumed_at = now()
                WHERE user_id = ? AND purpose = ? AND consumed_at IS NULL
                """, user.id(), purpose);
        String token = createToken(purpose, user.id(), null, expiry);
        String message = switch (purpose) {
            case "INVITATION" -> "Set a password and activate your TriageIQ "
                    + user.role().toLowerCase(Locale.ROOT) + " account:\n\n";
            case "RESET_PASSWORD" -> "Use this link to reset your TriageIQ password:\n\n";
            default -> "Verify your TriageIQ account by opening this link:\n\n";
        };
        mailSender.sendMessage(user.email(), subject,
                message + link(path, token) + "\n\nThe link expires in "
                        + expiry.toHours() + " hour(s). If you did not request this, "
                        + "you can ignore this message.");
    }

    private void issueCompanyVerification(UUID requestId, String email, String companyName) {
        jdbcTemplate.update("""
                UPDATE email_action_tokens SET consumed_at = now()
                WHERE company_signup_id = ? AND consumed_at IS NULL
                """, requestId);
        String token = createToken("VERIFY_EMAIL", null, requestId, VERIFY_EXPIRY);
        mailSender.sendMessage(email, "Verify your TriageIQ workspace",
                "Confirm your company email and activate the " + companyName
                        + " workspace:\n\n" + link("/verify-email", token)
                        + "\n\nThis link expires in 24 hours. If you did not request this, "
                        + "you can ignore this message.");
    }

    private String createToken(String purpose, UUID userId, UUID companySignupId,
                               Duration expiry) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbcTemplate.update("""
                INSERT INTO email_action_tokens
                    (token_hash, purpose, user_id, company_signup_id, expires_at)
                VALUES (?, ?, ?, ?, now() + (? * interval '1 second'))
                """, hashToken(token), purpose, userId, companySignupId, expiry.toSeconds());
        return token;
    }

    private TokenSubject consumeToken(String token, String purpose) {
        if (token == null || token.isBlank() || token.length() > 128) {
            throw invalidToken();
        }
        List<TokenSubject> subjects = jdbcTemplate.query("""
                UPDATE email_action_tokens
                SET consumed_at = now()
                WHERE token_hash = ? AND purpose = ? AND consumed_at IS NULL
                  AND expires_at > now()
                RETURNING user_id, company_signup_id
                """, (result, row) -> new TokenSubject(
                result.getObject("user_id", UUID.class),
                result.getObject("company_signup_id", UUID.class)),
                hashToken(token), purpose);
        if (subjects.isEmpty()) {
            throw invalidToken();
        }
        return subjects.get(0);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void requireEmailDelivery() {
        if (!mailSender.enabled()) {
            throw new TriageException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Account email delivery is unavailable. Configure SMTP before using signup, "
                            + "invitations, verification, or password recovery.",
                    "/problems/email-delivery-unavailable");
        }
    }

    private String link(String path, String token) {
        return publicBaseUrl + path + "#token=" + token;
    }

    private String normalizeSlug(String value) {
        String slug = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!slug.matches(SLUG_PATTERN)) {
            throw invalidSignup();
        }
        return slug;
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private void validatePassword(String password) {
        int bytes = password == null ? 0 : password.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < 12 || bytes > 72) {
            throw new TriageException(HttpStatus.BAD_REQUEST,
                    "Password must contain 12 to 72 UTF-8 bytes",
                    "/problems/invalid-password");
        }
    }

    private TriageException invalidSignup() {
        return new TriageException(HttpStatus.BAD_REQUEST,
                "The signup details are invalid", "/problems/invalid-signup");
    }

    private TriageException invalidToken() {
        return new TriageException(HttpStatus.BAD_REQUEST, INVALID_TOKEN_MESSAGE,
                "/problems/invalid-email-action-token");
    }

    private record TokenSubject(UUID userId, UUID companySignupId) {}
    private record CompanySignup(UUID id, String tenantName, String tenantSlug,
                                 String adminName, String adminEmail,
                                 String adminPasswordHash) {
        private CompanySignup(String tenantName, String tenantSlug, String adminName,
                              String adminEmail, String adminPasswordHash) {
            this(null, tenantName, tenantSlug, adminName, adminEmail, adminPasswordHash);
        }

        private CompanySignup(UUID id, String tenantName) {
            this(id, tenantName, null, null, null, null);
        }
    }
    public record WorkspaceOption(String companyName, String workspaceSlug) {}
    public record VerificationResult(String status, String workspaceSlug, String email) {}
}
