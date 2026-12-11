package com.triageiq.integration;

import com.triageiq.audit.AuditService;
import com.triageiq.ticket.TicketDto;
import com.triageiq.ticket.TicketRepository;
import com.triageiq.ticket.TicketStatus;
import com.triageiq.ticket.TicketService;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookIntakeService {
    private final JdbcTemplate jdbcTemplate;
    private final TicketService ticketService;
    private final TicketRepository ticketRepository;
    private final AuditService auditService;

    public WebhookIntakeService(JdbcTemplate jdbcTemplate, TicketService ticketService,
                                TicketRepository ticketRepository, AuditService auditService) {
        this.jdbcTemplate = jdbcTemplate;
        this.ticketService = ticketService;
        this.ticketRepository = ticketRepository;
        this.auditService = auditService;
    }

    @Transactional
    public IntakeResult ingest(WebhookIntegrationService.VerifiedIntegration integration,
                               String externalEventId, TicketDto.CreateRequest request) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO webhook_event_receipts (tenant_id, integration_id, event_id)
                VALUES (?, ?, ?)
                ON CONFLICT (integration_id, event_id) DO NOTHING
                """, integration.tenantId(), integration.integrationId(), externalEventId);
        if (inserted == 0) {
            List<IntakeResult> priorResults = jdbcTemplate.query("""
                    SELECT r.ticket_id, t.status
                    FROM webhook_event_receipts r
                    JOIN tickets t ON t.tenant_id = r.tenant_id AND t.id = r.ticket_id
                    WHERE r.integration_id = ? AND r.event_id = ?
                    """, (result, row) -> new IntakeResult(
                    result.getObject("ticket_id", UUID.class),
                    true,
                    TicketStatus.valueOf(result.getString("status"))),
                    integration.integrationId(), externalEventId);
            if (priorResults.isEmpty() || priorResults.get(0).ticketId() == null) {
                throw new IllegalStateException(
                        "A previously accepted webhook event has no ticket reference");
            }
            return priorResults.get(0);
        }

        TicketDto.CreatedResponse ticket = ticketService.create(
                integration.tenantId(), integration.createdBy(), request);
        ticketRepository.flush();
        auditService.record(integration.tenantId(), integration.createdBy(), ticket.ticketId(),
                "INTEGRATION_TICKET_CREATED", java.util.Map.of(
                        "integrationId", integration.integrationId().toString(),
                        "source", integration.source().name()));
        int updated = jdbcTemplate.update("""
                UPDATE webhook_event_receipts SET ticket_id = ?
                WHERE integration_id = ? AND event_id = ? AND ticket_id IS NULL
                """, ticket.ticketId(), integration.integrationId(), externalEventId);
        if (updated != 1) {
            throw new IllegalStateException("Unable to finalize webhook event receipt");
        }
        return new IntakeResult(ticket.ticketId(), false, ticket.status());
    }

    public record IntakeResult(UUID ticketId, boolean duplicate, TicketStatus status) {}
}
