package com.triageiq.ticket;

import com.triageiq.security.SecurityContext;
import com.triageiq.security.User;
import com.triageiq.security.UserRepository;
import com.triageiq.common.PageableLimits;
import com.triageiq.common.TriageException;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {
    private final TicketService ticketService;
    private final SecurityContext securityContext;
    private final UserRepository userRepository;

    public TicketController(TicketService ticketService, SecurityContext securityContext,
                            UserRepository userRepository) {
        this.ticketService = ticketService;
        this.securityContext = securityContext;
        this.userRepository = userRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAnyRole('CLIENT','AGENT','LEAD','ADMIN')")
    public TicketDto.CreatedResponse create(
            Authentication authentication,
            @Valid @RequestBody TicketDto.CreateRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        UUID userId = securityContext.userId(authentication);
        boolean clientOnly = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CLIENT"));
        if (clientOnly) {
            User customer = userRepository.findByTenantIdAndId(tenantId, userId)
                    .orElseThrow(() -> new TriageException(
                            HttpStatus.UNAUTHORIZED, "Account is no longer available",
                            "/problems/authentication"));
            request = new TicketDto.CreateRequest(
                    request.subject(), request.body(), request.customerRef(), customer.email());
        }
        return ticketService.create(
                tenantId,
                userId,
                request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENT','AGENT','LEAD','ADMIN','AUDITOR')")
    public TicketDto.Response get(Authentication authentication, @PathVariable UUID id) {
        boolean clientOnly = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CLIENT"));
        return ticketService.get(
                securityContext.tenantId(authentication),
                id,
                securityContext.userId(authentication),
                clientOnly);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CLIENT','AGENT','LEAD','ADMIN','AUDITOR')")
    public Page<TicketDto.Response> list(
            Authentication authentication,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) Priority priority,
            @PageableDefault(size = 20) Pageable pageable) {
        Pageable validatedPageable = PageableLimits.validate(pageable);
        boolean clientOnly = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CLIENT"));
        if (clientOnly) {
            return ticketService.listForClient(
                    securityContext.tenantId(authentication),
                    securityContext.userId(authentication), validatedPageable);
        }
        return ticketService.list(
                securityContext.tenantId(authentication), status, priority,
                validatedPageable);
    }

    @PostMapping("/{id}/retriage")
    @PreAuthorize("hasRole('LEAD')")
    public void retriage(Authentication authentication, @PathVariable UUID id) {
        ticketService.retriage(securityContext.tenantId(authentication), id);
    }

    @GetMapping("/{id}/draft")
    @PreAuthorize("hasAnyRole('AGENT','LEAD','ADMIN')")
    public TicketDto.DraftResponse getDraft(
            Authentication authentication, @PathVariable UUID id) {
        return ticketService.getDraft(securityContext.tenantId(authentication), id);
    }

    @PostMapping("/{id}/draft")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENT')")
    public TicketDto.CreatedDraftResponse createDraft(
            Authentication authentication, @PathVariable UUID id,
            @Valid @RequestBody TicketDto.CreateDraftRequest request) {
        return ticketService.createAgentDraft(
                securityContext.tenantId(authentication), id, request);
    }

    @PostMapping("/{id}/draft/approve")
    @PreAuthorize("hasRole('AGENT')")
    public TicketDto.ApprovalResponse approveDraft(Authentication authentication,
                                                   @PathVariable UUID id,
                                                   @Valid @RequestBody
                                                   TicketDto.ApproveDraftRequest request) {
        return ticketService.approveDraft(
                securityContext.tenantId(authentication),
                id,
                securityContext.userId(authentication),
                request);
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasRole('LEAD')")
    public void assign(Authentication authentication,
                       @PathVariable UUID id,
                       @Valid @RequestBody TicketDto.AssignRequest request) {
        ticketService.assign(
                securityContext.tenantId(authentication), id, request);
    }
}
