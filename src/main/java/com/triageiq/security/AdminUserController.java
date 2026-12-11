package com.triageiq.security;

import com.triageiq.audit.AuditService;
import com.triageiq.common.TriageException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {
    private final UserRepository users;
    private final SecurityContext securityContext;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final AuthWorkflowService authWorkflowService;

    public AdminUserController(UserRepository users, SecurityContext securityContext,
                               PasswordEncoder passwordEncoder, AuditService auditService,
                               AuthWorkflowService authWorkflowService) {
        this.users = users;
        this.securityContext = securityContext;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.authWorkflowService = authWorkflowService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<UserResponse> list(Authentication authentication) {
        UUID tenantId = securityContext.tenantId(authentication);
        return users.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(UserResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public CreatedUserResponse invite(Authentication authentication,
                                      @Valid @RequestBody CreateUserRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        UUID actorId = securityContext.userId(authentication);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String role = request.role().name();
        if (users.existsByTenantIdAndEmailIgnoreCase(tenantId, email)) {
            throw new TriageException(
                    HttpStatus.CONFLICT, "User already exists in this tenant",
                    "/problems/user-already-exists");
        }

        User user = users.save(new User(
                tenantId, email,
                passwordEncoder.encode(UUID.randomUUID() + UUID.randomUUID().toString()),
                request.fullName().trim(), role, false, false));
        authWorkflowService.invite(tenantId, user);
        auditService.record(tenantId, actorId, null, "USER_INVITED", Map.of(
                "userId", user.id().toString(),
                "role", role));
        return new CreatedUserResponse(user.id(), email, role, true);
    }

    @PostMapping("/{userId}/invitation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    public void resendInvitation(Authentication authentication,
                                 @PathVariable UUID userId) {
        UUID tenantId = securityContext.tenantId(authentication);
        UUID actorId = securityContext.userId(authentication);
        User user = managedUser(tenantId, userId);
        if (user.emailVerified() || user.active()) {
            throw new TriageException(
                    HttpStatus.CONFLICT, "An active user does not need an invitation",
                    "/problems/user-already-active");
        }
        authWorkflowService.invite(tenantId, user);
        auditService.record(tenantId, actorId, null, "USER_INVITATION_RESENT",
                Map.of("userId", user.id().toString()));
    }

    @PatchMapping("/{userId}")
    @Transactional
    public UserResponse update(Authentication authentication, @PathVariable UUID userId,
                               @Valid @RequestBody UpdateUserRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        UUID actorId = securityContext.userId(authentication);
        User user = managedUser(tenantId, userId);
        if (request.active() == null && request.role() == null) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "Provide a role or active state to update",
                    "/problems/empty-user-update");
        }
        if (request.role() != null) {
            user.setRole(request.role().name());
        }
        if (request.active() != null) {
            if (request.active() && !user.emailVerified()) {
                throw new TriageException(
                        HttpStatus.CONFLICT, "User must accept the invitation first",
                        "/problems/user-email-not-verified");
            }
            user.setActive(request.active());
        }
        users.save(user);
        auditService.record(tenantId, actorId, null, "USER_UPDATED", Map.of(
                "userId", user.id().toString(),
                "role", user.role(),
                "active", user.active()));
        return UserResponse.from(user);
    }

    private User managedUser(UUID tenantId, UUID userId) {
        User user = users.findByTenantIdAndId(tenantId, userId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "User not found", "/problems/user-not-found"));
        if (!List.of("AGENT", "LEAD").contains(user.role())) {
            throw new TriageException(
                    HttpStatus.FORBIDDEN, "Only agent and lead accounts can be managed here",
                    "/problems/user-role-not-manageable");
        }
        return user;
    }

    public record CreateUserRequest(
            @Email @NotBlank @Size(max = 255) String email,
            @NotBlank @Size(max = 255) String fullName,
            @NotNull ProvisionableRole role) {}

    public record UpdateUserRequest(ProvisionableRole role, Boolean active) {}

    public enum ProvisionableRole {
        AGENT,
        LEAD
    }

    public record CreatedUserResponse(
            UUID userId, String email, String role, boolean invitationPending) {}

    public record UserResponse(UUID userId, String email, String fullName, String role,
                              boolean active, boolean emailVerified) {
        static UserResponse from(User user) {
            return new UserResponse(user.id(), user.email(), user.fullName(), user.role(),
                    user.active(), user.emailVerified());
        }
    }
}
