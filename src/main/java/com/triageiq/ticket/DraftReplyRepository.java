package com.triageiq.ticket;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DraftReplyRepository extends JpaRepository<DraftReply, UUID> {
    Optional<DraftReply> findFirstByTenantIdAndTicketIdOrderByCreatedAtDesc(UUID tenantId, UUID ticketId);

    List<DraftReply> findAllByApprovedDraftEncryptedIsNullAndApprovedDraftIsNotNull(
            Pageable pageable);
}
