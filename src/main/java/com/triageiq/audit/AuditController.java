package com.triageiq.audit;

import com.triageiq.security.SecurityContext;
import com.triageiq.common.PageableLimits;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final AuditLogRepository repository;
    private final SecurityContext securityContext;

    public AuditController(AuditLogRepository repository,
                           SecurityContext securityContext) {
        this.repository = repository;
        this.securityContext = securityContext;
    }

    @GetMapping
    @PreAuthorize("hasRole('AUDITOR')")
    public Page<AuditEntry> get(Authentication authentication,
                                @PageableDefault(size = 50) Pageable pageable) {
        UUID tenantId = securityContext.tenantId(authentication);
        return repository.findByTenantId(tenantId, PageableLimits.validate(pageable))
                .map(entry -> new AuditEntry(
                        entry.id(), entry.actorUserId(), entry.ticketId(),
                        entry.action(), entry.details(), entry.createdAt()));
    }

    public record AuditEntry(
            UUID id, UUID actorUserId, UUID ticketId,
            String action, String details, java.time.Instant createdAt) {
    }
}
