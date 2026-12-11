package com.triageiq.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.pipeline.TicketPipelineRequest;
import com.triageiq.pipeline.TicketPipelineRequestRepository;
import com.triageiq.pii.AesGcmEncryptor;
import com.triageiq.pii.PiiMaskingResult;
import com.triageiq.pii.PiiMaskingService;
import com.triageiq.pii.PiiDetector;
import com.triageiq.pii.PiiOutputScanner;
import com.triageiq.pii.PiiType;
import com.triageiq.routing.Team;
import com.triageiq.routing.TeamRepository;
import com.triageiq.security.UserRepository;
import java.util.EnumMap;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketServiceTest {
    private final TicketRepository tickets = mock(TicketRepository.class);
    private final PiiMaskingService masking = mock(PiiMaskingService.class);
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor(
            new com.triageiq.pii.PiiEncryptionProperties(
                    "0123456789abcdef0123456789abcdef"));
    private final TicketPipelineRequestRepository pipelineRequests =
            mock(TicketPipelineRequestRepository.class);
    private final DraftReplyRepository drafts = mock(DraftReplyRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ReplyDeliveryRepository replyDeliveries =
            mock(ReplyDeliveryRepository.class);
    private final PiiOutputScanner outputScanner = new PiiOutputScanner(new PiiDetector());
    private final TicketService service =
            new TicketService(
                    tickets, masking, encryptor, pipelineRequests, drafts,
                    outputScanner, teams, users, replyDeliveries, false);

    @Test
    void createReturnsAcceptedTicketAndStartsPipeline() {
        UUID tenantId = UUID.randomUUID();
        UUID createdBy = UUID.randomUUID();
        TicketDto.CreateRequest request =
                new TicketDto.CreateRequest(
                        "Payment issue", "Please help", "customer-1", "client@example.com");

        when(masking.mask(eq(tenantId), any(UUID.class), any(String.class)))
                .thenReturn(new PiiMaskingResult(
                        "Please help", new EnumMap<>(PiiType.class)));
        when(tickets.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tickets.findByTenantIdAndId(eq(tenantId), any(UUID.class)))
                .thenReturn(Optional.empty());

        TicketDto.CreatedResponse response =
                service.create(tenantId, createdBy, request);

        assertThat(response.status()).isEqualTo(TicketStatus.TRIAGING);
        assertThat(response.ticketId()).isNotNull();
        verify(pipelineRequests).save(any(TicketPipelineRequest.class));
    }

    @Test
    void ticketCreationQueuesCustomerAcknowledgementWhenEmailIsEnabled() {
        UUID tenantId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(masking.mask(eq(tenantId), any(UUID.class), any(String.class)))
                .thenReturn(new PiiMaskingResult(
                        "Please help", new EnumMap<>(PiiType.class)));
        when(tickets.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(drafts.save(any(DraftReply.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TicketService emailEnabledService = new TicketService(
                tickets, masking, encryptor, pipelineRequests, drafts,
                outputScanner, teams, users, replyDeliveries, true);

        TicketDto.CreatedResponse response = emailEnabledService.create(
                tenantId, actorId,
                new TicketDto.CreateRequest(
                        "Payment issue", "Please help", null, "client@example.com"));

        org.mockito.ArgumentCaptor<DraftReply> draftCaptor =
                org.mockito.ArgumentCaptor.forClass(DraftReply.class);
        verify(drafts).save(draftCaptor.capture());
        DraftReply acknowledgement = draftCaptor.getValue();
        assertThat(acknowledgement.status()).isEqualTo("APPROVED");
        assertThat(encryptor.decrypt(acknowledgement.approvedDraftEncrypted()))
                .contains(response.ticketId().toString())
                .contains("support team is reviewing");
        org.mockito.ArgumentCaptor<ReplyDelivery> deliveryCaptor =
                org.mockito.ArgumentCaptor.forClass(ReplyDelivery.class);
        verify(replyDeliveries).save(deliveryCaptor.capture());
        assertThat(deliveryCaptor.getValue().deliveryType())
                .isEqualTo(ReplyDeliveryType.ACKNOWLEDGEMENT);
    }

    @Test
    void createMasksSubjectAndEncryptsOriginalSubject() {
        UUID tenantId = UUID.randomUUID();
        String rawSubject = "Contact jane@example.com";
        String rawCustomerRef = "jane@example.com";
        when(masking.mask(eq(tenantId), any(UUID.class), any(String.class)))
                .thenReturn(new PiiMaskingResult(
                        "masked body", new EnumMap<>(PiiType.class)));
        when(tickets.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketDto.CreatedResponse response = service.create(
                tenantId,
                UUID.randomUUID(),
                new TicketDto.CreateRequest(
                        rawSubject, "Body", rawCustomerRef, "jane@example.com"));

        org.mockito.ArgumentCaptor<Ticket> savedTicket =
                org.mockito.ArgumentCaptor.forClass(Ticket.class);
        verify(tickets, org.mockito.Mockito.times(2)).save(savedTicket.capture());
        Ticket ticket = savedTicket.getValue();
        assertThat(ticket.id()).isEqualTo(response.ticketId());
        assertThat(ticket.subject()).doesNotContain("jane@example.com")
                .contains("<EMAIL_REDACTED>");
        assertThat(encryptor.decrypt(ticket.subjectOriginal())).isEqualTo(rawSubject);
        assertThat(ticket.customerRef()).doesNotContain("jane@example.com");
        assertThat(encryptor.decrypt(ticket.customerRefOriginal())).isEqualTo(rawCustomerRef);
        assertThat(ticket.customerEmailMasked()).doesNotContain("jane@example.com");
        assertThat(encryptor.decrypt(ticket.customerEmailOriginal()))
                .isEqualTo("jane@example.com");
    }

    @Test
    void approvedDraftIsEncryptedAtRestAndDecryptedForAuthorizedRead() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        String approved = "Reply to jane@example.com";
        DraftReply draft = new DraftReply(tenantId, ticketId, "masked reply");
        Ticket ticket = new Ticket(
                tenantId, UUID.randomUUID(), "customer", new byte[12],
                "masked-email", encryptor.encrypt("client@example.com"), "subject",
                new byte[12], new byte[12], "masked");
        when(drafts.findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId))
                .thenReturn(Optional.of(draft));
        when(tickets.findByTenantIdAndId(tenantId, ticketId)).thenReturn(Optional.of(ticket));
        String maskedForApproval = outputScanner.scanAndRedact(approved);
        when(masking.unmask(tenantId, ticketId, maskedForApproval)).thenReturn(approved);

        TicketDto.ApprovalResponse response = service.approveDraft(
                tenantId, ticketId, actorId, new TicketDto.ApproveDraftRequest(approved));

        assertThat(response.deliveryStatus()).isEqualTo("WAITING_FOR_SMTP_CONFIGURATION");
        assertThat(draft.legacyApprovedDraft()).isNull();
        assertThat(encryptor.decrypt(draft.approvedDraftEncrypted())).isEqualTo(approved);
        assertThat(ticket.status()).isEqualTo(TicketStatus.APPROVED);
        assertThat(service.getDraft(tenantId, ticketId).approvedDraft()).isEqualTo(approved);
        verify(masking).unmask(tenantId, ticketId, maskedForApproval);
        verify(drafts).save(draft);
        org.mockito.ArgumentCaptor<ReplyDelivery> deliveryCaptor =
                org.mockito.ArgumentCaptor.forClass(ReplyDelivery.class);
        verify(replyDeliveries).save(deliveryCaptor.capture());
        assertThat(deliveryCaptor.getValue().ticketId()).isEqualTo(ticketId);
    }

    @Test
    void approvingLegacyTicketWithoutRecipientDoesNotQueueDelivery() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        DraftReply draft = new DraftReply(tenantId, ticketId, "masked reply");
        Ticket ticket = new Ticket(
                tenantId, UUID.randomUUID(), "customer", new byte[12],
                null, null, "subject", new byte[12], new byte[12], "masked");
        when(drafts.findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId))
                .thenReturn(Optional.of(draft));
        when(tickets.findByTenantIdAndId(tenantId, ticketId)).thenReturn(Optional.of(ticket));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.approveDraft(
                        tenantId, ticketId, UUID.randomUUID(),
                        new TicketDto.ApproveDraftRequest("Reviewed reply")))
                .isInstanceOf(com.triageiq.common.TriageException.class)
                .hasMessageContaining("no recipient email");

        org.mockito.Mockito.verify(replyDeliveries, org.mockito.Mockito.never())
                .save(any(ReplyDelivery.class));
        org.mockito.Mockito.verify(drafts, org.mockito.Mockito.never()).save(any(DraftReply.class));
    }

    @Test
    void assignUpdatesOnlyTenantScopedTicket() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        Ticket ticket = new Ticket(
                tenantId, UUID.randomUUID(), "customer", new byte[12],
                null, null, "subject", new byte[12], new byte[12], "masked");
        when(teams.findByTenantIdAndIdAndActiveTrue(tenantId, teamId))
                .thenReturn(Optional.of(mock(Team.class)));
        when(tickets.findByTenantIdAndId(tenantId, ticketId))
                .thenReturn(Optional.of(ticket));

        service.assign(tenantId, ticketId,
                new TicketDto.AssignRequest(teamId, null));

        assertThat(ticket.assignedTeamId()).isEqualTo(teamId);
        verify(tickets).save(ticket);
    }

    @Test
    void assignRejectsTeamOutsideTicketTenant() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID foreignTeamId = UUID.randomUUID();
        Ticket ticket = new Ticket(
                tenantId, UUID.randomUUID(), "customer", new byte[12],
                null, null, "subject", new byte[12], new byte[12], "masked");
        when(tickets.findByTenantIdAndId(tenantId, ticketId))
                .thenReturn(Optional.of(ticket));
        when(teams.findByTenantIdAndIdAndActiveTrue(tenantId, foreignTeamId))
                .thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.assign(
                        tenantId, ticketId, new TicketDto.AssignRequest(foreignTeamId, null)))
                .isInstanceOf(com.triageiq.common.TriageException.class);

        org.mockito.Mockito.verify(tickets, org.mockito.Mockito.never()).save(ticket);
    }

    @Test
    void agentReplyIsSavedAsMaskedDraftForReview() {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        Ticket ticket = new Ticket(
                tenantId, UUID.randomUUID(), "customer", new byte[12],
                "masked-email", new byte[12], "subject", new byte[12],
                new byte[12], "masked");
        when(tickets.findByTenantIdAndId(tenantId, ticketId)).thenReturn(Optional.of(ticket));
        when(drafts.findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId))
                .thenReturn(Optional.empty());
        when(masking.mask(tenantId, ticketId, "We checked the order and it is shipped."))
                .thenReturn(new PiiMaskingResult(
                        "We checked the order and it is shipped.",
                        new EnumMap<>(PiiType.class)));
        when(drafts.save(any(DraftReply.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tickets.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketDto.CreatedDraftResponse response = service.createAgentDraft(
                tenantId, ticketId,
                new TicketDto.CreateDraftRequest("We checked the order and it is shipped."));

        assertThat(response.status()).isEqualTo("PENDING_REVIEW");
        assertThat(ticket.status()).isEqualTo(TicketStatus.DRAFT_READY);
        verify(replyDeliveries, org.mockito.Mockito.never()).save(any(ReplyDelivery.class));
    }
}
