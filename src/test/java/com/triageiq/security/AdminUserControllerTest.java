package com.triageiq.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.audit.AuditService;
import com.triageiq.common.TriageException;
import java.util.UUID;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminUserControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final SecurityContext securityContext = mock(SecurityContext.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AuditService auditService = mock(AuditService.class);
    private final AuthWorkflowService authWorkflowService = mock(AuthWorkflowService.class);
    private final AdminUserController controller = new AdminUserController(
            users, securityContext, passwordEncoder, auditService, authWorkflowService);

    @Test
    void createsPendingTenantScopedAgentAndSendsInvitation() {
        Authentication authentication = mock(Authentication.class);
        UUID tenantId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(securityContext.tenantId(authentication)).thenReturn(tenantId);
        when(securityContext.userId(authentication)).thenReturn(actorId);
        when(users.existsByTenantIdAndEmailIgnoreCase(tenantId, "agent@example.com"))
                .thenReturn(false);
        when(passwordEncoder.encode(any(String.class))).thenReturn("unusable-random-hash");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserController.CreatedUserResponse response = controller.invite(
                authentication,
                new AdminUserController.CreateUserRequest(
                        " Agent@Example.com ", " Support Agent ",
                        AdminUserController.ProvisionableRole.AGENT));

        assertThat(response.email()).isEqualTo("agent@example.com");
        assertThat(response.role()).isEqualTo("AGENT");
        assertThat(response.invitationPending()).isTrue();
        org.mockito.ArgumentCaptor<User> userCaptor =
                org.mockito.ArgumentCaptor.forClass(User.class);
        verify(users).save(userCaptor.capture());
        User invited = userCaptor.getValue();
        assertThat(invited.tenantId()).isEqualTo(tenantId);
        assertThat(invited.active()).isFalse();
        assertThat(invited.emailVerified()).isFalse();
        verify(authWorkflowService).invite(tenantId, invited);
        verify(auditService).record(
                tenantId, actorId, null, "USER_INVITED",
                java.util.Map.of(
                        "userId", response.userId().toString(),
                        "role", "AGENT"));
    }

    @Test
    void rejectsDuplicateUserWithinTenant() {
        Authentication authentication = mock(Authentication.class);
        UUID tenantId = UUID.randomUUID();
        when(securityContext.tenantId(authentication)).thenReturn(tenantId);
        when(users.existsByTenantIdAndEmailIgnoreCase(tenantId, "agent@example.com"))
                .thenReturn(true);

        assertThatThrownBy(() -> controller.invite(
                        authentication,
                        new AdminUserController.CreateUserRequest(
                                "agent@example.com", "Agent",
                                AdminUserController.ProvisionableRole.AGENT)))
                .isInstanceOf(TriageException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void cannotManageAnotherTenantsUser() {
        Authentication authentication = mock(Authentication.class);
        UUID tenantId = UUID.randomUUID();
        UUID otherTenantUserId = UUID.randomUUID();
        when(securityContext.tenantId(authentication)).thenReturn(tenantId);
        when(users.findByTenantIdAndId(tenantId, otherTenantUserId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.update(
                        authentication, otherTenantUserId,
                        new AdminUserController.UpdateUserRequest(null, false)))
                .isInstanceOf(TriageException.class)
                .hasMessageContaining("User not found");
    }
}
