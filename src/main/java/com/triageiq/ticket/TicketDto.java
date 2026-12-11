package com.triageiq.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;
import java.time.Instant;
import java.util.UUID;
import com.triageiq.pipeline.Sentiment;

public final class TicketDto {
    private TicketDto() {}

    public record CreateRequest(
            @NotBlank @Size(max = 255) String subject,
            @NotBlank @Size(max = 20_000) String body,
            @Size(max = 255) String customerRef,
            @NotBlank @Email @Size(max = 255) String customerEmail
    ) {}

    public record CreatedResponse(UUID ticketId, TicketStatus status) {}

    public record CreateDraftRequest(
            @NotBlank @Size(max = 20_000) String replyText) {}

    public record CreatedDraftResponse(UUID draftId, UUID ticketId, String status) {}

    public record Response(
            UUID id,
            UUID tenantId,
            String subject,
            String bodyMasked,
            TicketStatus status,
            Priority priority,
            Category category,
            Sentiment sentiment,
            Integer urgencyScore,
            Double aiConfidence,
            UUID assignedTeamId,
            UUID assignedAgentId,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static Response from(Ticket ticket) {
            return new Response(
                    ticket.id(), ticket.tenantId(), ticket.subject(), ticket.bodyMasked(),
                    ticket.status(), ticket.priority(), ticket.category(), ticket.sentiment(),
                    ticket.urgencyScore(), ticket.aiConfidence(), ticket.assignedTeamId(),
                    ticket.assignedAgentId(), ticket.createdAt(), ticket.updatedAt());
        }
    }

    public record AssignRequest(UUID teamId, UUID agentId) {}
    public record ApproveDraftRequest(
            @NotBlank @Size(max = 20_000) String approvedDraft) {}
    public record DraftResponse(
            UUID id,
            UUID ticketId,
            String maskedDraft,
            String approvedDraft,
            String status,
            String deliveryStatus) {}

    public record ApprovalResponse(String status, String deliveryStatus) {}
}
