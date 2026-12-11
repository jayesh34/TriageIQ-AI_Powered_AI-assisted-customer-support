package com.triageiq.ticket;

import com.triageiq.audit.AuditService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReplyDeliveryQueue {
    private final ReplyDeliveryRepository deliveries;
    private final AuditService auditService;

    public ReplyDeliveryQueue(ReplyDeliveryRepository deliveries,
                              AuditService auditService) {
        this.deliveries = deliveries;
        this.auditService = auditService;
    }

    @Transactional
    public Optional<ClaimedDelivery> claimNext() {
        return deliveries.claimNextReady().map(delivery -> {
            delivery.markProcessing();
            return new ClaimedDelivery(
                    delivery.id(), delivery.tenantId(), delivery.ticketId(), delivery.draftId());
        });
    }

    @Transactional
    public void complete(UUID deliveryId) {
        ReplyDelivery delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed reply delivery disappeared"));
        delivery.markSent();
        auditService.record(delivery.tenantId(), null, delivery.ticketId(),
                switch (delivery.deliveryType()) {
                    case ACKNOWLEDGEMENT -> "CUSTOMER_ACKNOWLEDGEMENT_SENT";
                    case AI_AUTO_REPLY -> "AI_AUTO_REPLY_SENT";
                    case AGENT_APPROVED -> "APPROVED_REPLY_SENT";
                }, Map.of(
                        "deliveryType", delivery.deliveryType().name(),
                        "draftId", delivery.draftId().toString(),
                        "attempts", delivery.attempts()));
    }

    @Transactional
    public void fail(UUID deliveryId, String errorType) {
        ReplyDelivery delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> new IllegalStateException(
                        "Claimed reply delivery disappeared"));
        boolean exhausted = delivery.markFailure(errorType);
        if (exhausted) {
            auditService.record(delivery.tenantId(), null, delivery.ticketId(),
                    "CUSTOMER_EMAIL_DELIVERY_FAILED", Map.of(
                            "deliveryType", delivery.deliveryType().name(),
                            "draftId", delivery.draftId().toString(),
                            "attempts", delivery.attempts(),
                            "errorType", errorType));
        }
    }

    public record ClaimedDelivery(UUID deliveryId, UUID tenantId,
                                 UUID ticketId, UUID draftId) {}
}
