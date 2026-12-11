package com.triageiq.ticket;

import com.triageiq.common.TriageException;
import com.triageiq.pii.AesGcmEncryptor;
import com.triageiq.pii.PiiMaskingService;
import com.triageiq.pii.PiiOutputScanner;
import com.triageiq.pipeline.TicketPipelineRequest;
import com.triageiq.pipeline.TicketPipelineRequestRepository;
import com.triageiq.routing.Team;
import com.triageiq.routing.TeamRepository;
import com.triageiq.security.UserRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {
    private final TicketRepository ticketRepository;
    private final PiiMaskingService maskingService;
    private final AesGcmEncryptor encryptor;
    private final TicketPipelineRequestRepository pipelineRequestRepository;
    private final DraftReplyRepository draftRepository;
    private final PiiOutputScanner outputScanner;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final ReplyDeliveryRepository replyDeliveryRepository;
    private final boolean emailDeliveryEnabled;

    public TicketService(TicketRepository ticketRepository,
                         PiiMaskingService maskingService,
                         AesGcmEncryptor encryptor,
                         TicketPipelineRequestRepository pipelineRequestRepository,
                         DraftReplyRepository draftRepository,
                         PiiOutputScanner outputScanner,
                         TeamRepository teamRepository,
                         UserRepository userRepository,
                         ReplyDeliveryRepository replyDeliveryRepository,
                         @Value("${triageiq.delivery.email.enabled:false}")
                         boolean emailDeliveryEnabled) {
        this.ticketRepository = ticketRepository;
        this.maskingService = maskingService;
        this.encryptor = encryptor;
        this.pipelineRequestRepository = pipelineRequestRepository;
        this.draftRepository = draftRepository;
        this.outputScanner = outputScanner;
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
        this.replyDeliveryRepository = replyDeliveryRepository;
        this.emailDeliveryEnabled = emailDeliveryEnabled;
    }

    @Transactional
    public TicketDto.CreatedResponse create(UUID tenantId, UUID createdBy,
                                            TicketDto.CreateRequest request) {
        String customerRef = request.customerRef();
        String maskedCustomerRef = customerRef == null
                ? null : outputScanner.scanAndRedact(customerRef);
        String maskedCustomerEmail = outputScanner.scanAndRedact(request.customerEmail());
        String maskedSubject = outputScanner.scanAndRedact(request.subject());
        Ticket seed = new Ticket(
                tenantId, createdBy, maskedCustomerRef,
                customerRef == null ? null : encryptor.encrypt(customerRef),
                maskedCustomerEmail, encryptor.encrypt(request.customerEmail()),
                maskedSubject, encryptor.encrypt(request.subject()),
                encryptor.encrypt(request.body()), "");
        Ticket saved = ticketRepository.save(seed);
        var masked = maskingService.mask(
                tenantId, saved.id(), request.subject() + "\n" + request.body());
        saved.setBodyMasked(masked.maskedText());
        saved = ticketRepository.save(saved);
        if (emailDeliveryEnabled) {
            enqueueAcknowledgement(saved);
        }
        pipelineRequestRepository.save(new TicketPipelineRequest(tenantId, saved.id()));
        return new TicketDto.CreatedResponse(saved.id(), TicketStatus.TRIAGING);
    }

    private void enqueueAcknowledgement(Ticket ticket) {
        String message = "We received your support request (ticket "
                + ticket.id() + "). Our support team is reviewing it. "
                + "We will follow up with you as soon as possible.";
        DraftReply acknowledgement = new DraftReply(
                ticket.tenantId(), ticket.id(), message);
        acknowledgement.approve(null, encryptor.encrypt(message));
        DraftReply savedAcknowledgement = draftRepository.save(acknowledgement);
        replyDeliveryRepository.save(new ReplyDelivery(
                ticket.tenantId(), ticket.id(), savedAcknowledgement.id(),
                ReplyDeliveryType.ACKNOWLEDGEMENT));
    }

    @Transactional(readOnly = true)
    public TicketDto.Response get(UUID tenantId, UUID ticketId, UUID actorId, boolean clientOnly) {
        Ticket ticket = ticketRepository
                .findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found"));
        if (clientOnly && !ticket.createdBy().equals(actorId)) {
            throw new TriageException(
                    HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found");
        }
        return TicketDto.Response.from(ticket);
    }

    @Transactional(readOnly = true)
    public Page<TicketDto.Response> list(UUID tenantId, TicketStatus status,
                                         Priority priority, Pageable pageable) {
        return ticketRepository.findTenantTickets(tenantId, status, priority, pageable)
                .map(TicketDto.Response::from);
    }

    @Transactional(readOnly = true)
    public Page<TicketDto.Response> listForClient(UUID tenantId, UUID actorId,
                                                  Pageable pageable) {
        return ticketRepository.findByTenantIdAndCreatedBy(tenantId, actorId, pageable)
                .map(TicketDto.Response::from);
    }

    @Transactional
    public void retriage(UUID tenantId, UUID ticketId) {
        Ticket ticket = ticketRepository.findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found"));
        ticket.setStatus(TicketStatus.TRIAGING);
        ticketRepository.save(ticket);
        pipelineRequestRepository.save(new TicketPipelineRequest(tenantId, ticketId));
    }

    @Transactional(readOnly = true)
    public TicketDto.DraftResponse getDraft(UUID tenantId, UUID ticketId) {
        DraftReply draft = draftRepository
                .findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Draft not found", "/problems/draft-not-found"));
        byte[] encryptedApprovedDraft = draft.approvedDraftEncrypted();
        String approvedDraft = encryptedApprovedDraft == null
                ? null : encryptor.decrypt(encryptedApprovedDraft);
        String deliveryStatus = replyDeliveryRepository
                .findFirstByTenantIdAndDraftId(tenantId, draft.id())
                .map(delivery -> "PENDING".equals(delivery.status()) && !emailDeliveryEnabled
                        ? "WAITING_FOR_SMTP_CONFIGURATION" : delivery.status())
                .orElse("NOT_QUEUED");
        return new TicketDto.DraftResponse(
                draft.id(), draft.ticketId(), draft.maskedDraft(),
                approvedDraft, draft.status(), deliveryStatus);
    }

    @Transactional
    public TicketDto.CreatedDraftResponse createAgentDraft(
            UUID tenantId, UUID ticketId, TicketDto.CreateDraftRequest request) {
        Ticket ticket = ticketRepository.findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found"));
        boolean pendingDraftExists = draftRepository
                .findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId)
                .filter(draft -> "PENDING_REVIEW".equals(draft.status()))
                .isPresent();
        if (pendingDraftExists) {
            throw new TriageException(
                    HttpStatus.CONFLICT, "A reply is already waiting for review",
                    "/problems/draft-already-pending");
        }

        String safeReply = outputScanner.scanAndRedact(request.replyText());
        String maskedReply = maskingService.mask(tenantId, ticketId, safeReply).maskedText();
        DraftReply draft = draftRepository.save(new DraftReply(
                tenantId, ticketId, maskedReply));
        ticket.setStatus(TicketStatus.DRAFT_READY);
        ticketRepository.save(ticket);
        return new TicketDto.CreatedDraftResponse(
                draft.id(), ticketId, "PENDING_REVIEW");
    }

    @Transactional
    public TicketDto.ApprovalResponse approveDraft(UUID tenantId, UUID ticketId, UUID actorId,
                                                  TicketDto.ApproveDraftRequest request) {
        DraftReply draft = draftRepository
                .findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Draft not found", "/problems/draft-not-found"));
        if (!"PENDING_REVIEW".equals(draft.status())) {
            throw new TriageException(
                    HttpStatus.CONFLICT, "Draft is no longer pending review",
                    "/problems/draft-already-reviewed");
        }
        Ticket ticket = ticketRepository.findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found"));
        if (ticket.customerEmailOriginal() == null) {
            throw new TriageException(
                    HttpStatus.CONFLICT,
                    "This ticket has no recipient email; an approved reply cannot be delivered",
                    "/problems/reply-recipient-missing");
        }
        String safeDraft = outputScanner.scanAndRedact(request.approvedDraft());
        String unmasked = maskingService.unmask(tenantId, ticketId, safeDraft);
        draft.approve(actorId, encryptor.encrypt(unmasked));
        draftRepository.save(draft);
        ticket.setStatus(TicketStatus.APPROVED);
        ticketRepository.save(ticket);
        replyDeliveryRepository.save(new ReplyDelivery(
                tenantId, ticketId, draft.id(), ReplyDeliveryType.AGENT_APPROVED));
        return new TicketDto.ApprovalResponse(
                "APPROVED",
                emailDeliveryEnabled ? "PENDING" : "WAITING_FOR_SMTP_CONFIGURATION");
    }

    @Transactional
    public void assign(UUID tenantId, UUID ticketId, TicketDto.AssignRequest request) {
        Ticket ticket = ticketRepository.findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Ticket not found", "/problems/ticket-not-found"));
        if (request.teamId() != null) {
            Team team = teamRepository.findByTenantIdAndIdAndActiveTrue(
                            tenantId, request.teamId())
                    .orElseThrow(() -> new TriageException(
                            HttpStatus.NOT_FOUND, "Team not found", "/problems/team-not-found"));
            if (ticket.category() != null
                    && !ticket.category().name().equalsIgnoreCase(team.category())) {
                throw new TriageException(
                        HttpStatus.BAD_REQUEST,
                        "Assigned team category must match ticket category",
                        "/problems/ticket-team-category-mismatch");
            }
            ticket.assignTeam(request.teamId());
        }
        if (request.agentId() != null) {
            userRepository.findByTenantIdAndIdAndRoleIgnoreCaseAndActiveTrue(
                            tenantId, request.agentId(), "AGENT")
                    .orElseThrow(() -> new TriageException(
                            HttpStatus.NOT_FOUND, "Agent not found", "/problems/agent-not-found"));
            ticket.assignAgent(request.agentId());
        }
        ticketRepository.save(ticket);
    }
}
