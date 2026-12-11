package com.triageiq.integration;

import com.triageiq.audit.AuditService;
import com.triageiq.security.SecurityContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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
@RequestMapping("/api/admin/integrations")
@PreAuthorize("hasRole('ADMIN')")
public class WebhookIntegrationAdminController {
    private final WebhookIntegrationService integrations;
    private final SecurityContext securityContext;
    private final AuditService auditService;

    public WebhookIntegrationAdminController(WebhookIntegrationService integrations,
                                             SecurityContext securityContext,
                                             AuditService auditService) {
        this.integrations = integrations;
        this.securityContext = securityContext;
        this.auditService = auditService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<WebhookIntegrationService.IntegrationSummary> list(
            Authentication authentication) {
        return integrations.list(securityContext.tenantId(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public WebhookIntegrationService.CreatedIntegration create(
            Authentication authentication,
            @Valid @RequestBody CreateIntegrationRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        WebhookIntegrationService.CreatedIntegration created = integrations.create(
                tenantId, securityContext.userId(authentication),
                request.source(), request.displayName());
        auditService.record(tenantId, securityContext.userId(authentication), null,
                "WEBHOOK_INTEGRATION_CREATED", Map.of(
                        "integrationId", created.id().toString(),
                        "source", created.source().name()));
        return created;
    }

    @PostMapping("/{integrationId}/rotate")
    @Transactional
    public WebhookIntegrationService.CreatedIntegration rotate(
            Authentication authentication, @PathVariable UUID integrationId) {
        UUID tenantId = securityContext.tenantId(authentication);
        WebhookIntegrationService.CreatedIntegration rotated =
                integrations.rotate(tenantId, integrationId);
        auditService.record(tenantId, securityContext.userId(authentication), null,
                "WEBHOOK_INTEGRATION_SECRET_ROTATED", Map.of(
                        "integrationId", rotated.id().toString(),
                        "source", rotated.source().name()));
        return rotated;
    }

    @PatchMapping("/{integrationId}")
    @Transactional
    public WebhookIntegrationService.IntegrationSummary setActive(
            Authentication authentication, @PathVariable UUID integrationId,
            @Valid @RequestBody IntegrationStatusRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        var updated = integrations.setActive(tenantId, integrationId, request.active());
        auditService.record(tenantId, securityContext.userId(authentication), null,
                request.active() ? "WEBHOOK_INTEGRATION_ENABLED" : "WEBHOOK_INTEGRATION_DISABLED",
                Map.of("integrationId", integrationId.toString()));
        return updated;
    }

    public record CreateIntegrationRequest(
            @NotNull WebhookIntegrationService.Source source,
            @NotBlank @Size(max = 100) String displayName) {}

    public record IntegrationStatusRequest(@NotNull Boolean active) {}
}
