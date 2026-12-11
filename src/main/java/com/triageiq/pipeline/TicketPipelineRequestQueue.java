package com.triageiq.pipeline;

import com.triageiq.audit.AuditService;
import com.triageiq.ticket.Ticket;
import com.triageiq.ticket.TicketRepository;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketPipelineRequestQueue {
    private final TicketPipelineRequestRepository requestRepository;
    private final TicketRepository ticketRepository;
    private final AuditService auditService;

    public TicketPipelineRequestQueue(
            TicketPipelineRequestRepository requestRepository,
            TicketRepository ticketRepository,
            AuditService auditService) {
        this.requestRepository = requestRepository;
        this.ticketRepository = ticketRepository;
        this.auditService = auditService;
    }

    @Transactional
    public Optional<ClaimedRequest> claimNext() {
        return requestRepository.claimNextReady().map(request -> {
            request.markProcessing();
            return new ClaimedRequest(request.id(), request.tenantId(), request.ticketId());
        });
    }

    @Transactional
    public void complete(UUID requestId) {
        TicketPipelineRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed ticket pipeline request disappeared"));
        request.markCompleted();
    }

    @Transactional
    public void fail(UUID requestId, String errorType) {
        TicketPipelineRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed ticket pipeline request disappeared"));
        if (request.markFailure(errorType)) {
            ticketRepository.markManualQueue(
                    request.tenantId(), request.ticketId());
            Ticket ticket = ticketRepository.findByTenantIdAndId(
                    request.tenantId(), request.ticketId()).orElseThrow(() ->
                    new IllegalStateException("Ticket disappeared after triage retries"));
            auditService.record(
                    request.tenantId(),
                    ticket.createdBy(),
                    request.ticketId(),
                    "AI_TRIAGE_RETRIES_EXHAUSTED",
                    Map.of(
                            "status", "MANUAL_QUEUE",
                            "attempts", request.attempts(),
                            "errorType", errorType));
        }
    }

    public record ClaimedRequest(UUID requestId, UUID tenantId, UUID ticketId) {}
}
