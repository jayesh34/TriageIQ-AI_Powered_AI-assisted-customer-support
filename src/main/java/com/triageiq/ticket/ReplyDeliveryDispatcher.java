package com.triageiq.ticket;

import com.triageiq.pii.AesGcmEncryptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReplyDeliveryDispatcher {
    private static final Logger log = LoggerFactory.getLogger(ReplyDeliveryDispatcher.class);

    private final ReplyDeliveryQueue queue;
    private final TicketRepository tickets;
    private final DraftReplyRepository drafts;
    private final AesGcmEncryptor encryptor;
    private final SmtpReplySender sender;

    public ReplyDeliveryDispatcher(ReplyDeliveryQueue queue,
                                   TicketRepository tickets,
                                   DraftReplyRepository drafts,
                                   AesGcmEncryptor encryptor,
                                   SmtpReplySender sender) {
        this.queue = queue;
        this.tickets = tickets;
        this.drafts = drafts;
        this.encryptor = encryptor;
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "${triageiq.delivery.email.poll-interval:5000}")
    public void dispatchNext() {
        if (!sender.enabled()) {
            return;
        }
        queue.claimNext().ifPresent(claim -> {
            try {
                Ticket ticket = tickets.findByTenantIdAndId(
                                claim.tenantId(), claim.ticketId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Ticket disappeared before reply delivery"));
                DraftReply draft = drafts.findById(claim.draftId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Approved draft disappeared before reply delivery"));
                if (!"APPROVED".equals(draft.status())
                        || ticket.customerEmailOriginal() == null
                        || draft.approvedDraftEncrypted() == null) {
                    throw new IllegalStateException(
                            "Approved reply is missing its recipient or encrypted content");
                }
                sender.send(encryptor.decrypt(ticket.customerEmailOriginal()),
                        ticket.id().toString(),
                        encryptor.decrypt(draft.approvedDraftEncrypted()));
                queue.complete(claim.deliveryId());
            } catch (RuntimeException exception) {
                log.warn("Approved reply delivery failed (type={})",
                        exception.getClass().getSimpleName());
                queue.fail(claim.deliveryId(), exception.getClass().getSimpleName());
            }
        });
    }
}
