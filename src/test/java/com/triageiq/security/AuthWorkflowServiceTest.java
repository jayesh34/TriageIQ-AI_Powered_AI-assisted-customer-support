package com.triageiq.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.triageiq.audit.AuditService;
import com.triageiq.common.TriageException;
import com.triageiq.ticket.SmtpReplySender;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthWorkflowServiceTest {
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final SmtpReplySender mailSender = mock(SmtpReplySender.class);
    private final AuditService auditService = mock(AuditService.class);
    private final AuthWorkflowService service = new AuthWorkflowService(
            jdbcTemplate, users, passwordEncoder, mailSender, auditService,
            "https://support.example.com");

    @Test
    @SuppressWarnings("unchecked")
    void customerSignupCreatesOnlyUnverifiedClientInExistingTenant() {
        when(mailSender.enabled()).thenReturn(true);
        UUID tenantId = UUID.randomUUID();
        doReturn(List.of(tenantId)).when(jdbcTemplate).query(
                anyString(), any(RowMapper.class), eq("acme"));
        when(users.existsByTenantIdAndEmailIgnoreCase(tenantId, "customer@example.com"))
                .thenReturn(false);
        when(passwordEncoder.encode("secure-password-123")).thenReturn("password-hash");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.signupCustomer(
                " Acme ", "Customer@Example.com", " Sample Customer ", "secure-password-123");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(users).save(userCaptor.capture());
        User user = userCaptor.getValue();
        assertThat(user.tenantId()).isEqualTo(tenantId);
        assertThat(user.role()).isEqualTo("CLIENT");
        assertThat(user.email()).isEqualTo("customer@example.com");
        assertThat(user.fullName()).isEqualTo("Sample Customer");
        assertThat(user.active()).isFalse();
        assertThat(user.emailVerified()).isFalse();
        verify(mailSender).sendMessage(
                eq("customer@example.com"), eq("Verify your TriageIQ account"),
                org.mockito.ArgumentMatchers.contains(
                        "https://support.example.com/verify-email#token="));
    }

    @Test
    @SuppressWarnings("unchecked")
    void customerSignupDoesNotCreateTenantForUnknownWorkspace() {
        when(mailSender.enabled()).thenReturn(true);
        doReturn(List.of()).when(jdbcTemplate).query(
                anyString(), any(RowMapper.class), eq("unknown"));

        service.signupCustomer(
                "unknown", "customer@example.com", "Sample Customer", "secure-password-123");

        verify(users, org.mockito.Mockito.never()).save(any(User.class));
        verify(mailSender, org.mockito.Mockito.never())
                .sendMessage(anyString(), anyString(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchesActiveWorkspacesByCompanyNameOrSlug() {
        List<AuthWorkflowService.WorkspaceOption> matches = List.of(
                new AuthWorkflowService.WorkspaceOption("Acme Support", "acme"));
        doReturn(matches).when(jdbcTemplate).query(
                anyString(), any(RowMapper.class), eq("acme"), eq("acme"));

        assertThat(service.searchWorkspaces(" Acme ")).containsExactlyElementsOf(matches);
    }

    @Test
    void ignoresWorkspaceSearchQueriesShorterThanTwoCharacters() {
        assertThat(service.searchWorkspaces(" a ")).isEmpty();
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void companySignupReturnsServiceUnavailableWhenSmtpIsDisabled() {
        when(mailSender.enabled()).thenReturn(false);

        assertThatThrownBy(() -> service.signupCompany(
                "Acme", "acme", "Admin", "admin@example.com", "secure-password-123"))
                .isInstanceOfSatisfying(TriageException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.problemType())
                            .isEqualTo("/problems/email-delivery-unavailable");
                });
        verifyNoInteractions(jdbcTemplate, users);
    }
}
