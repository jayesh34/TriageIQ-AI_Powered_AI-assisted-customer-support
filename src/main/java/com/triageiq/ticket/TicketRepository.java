package com.triageiq.ticket;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {
    Optional<Ticket> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.tenantId = :tenantId and t.id = :id")
    Optional<Ticket> findByTenantIdAndIdForUpdate(
            @Param("tenantId") UUID tenantId, @Param("id") UUID id);

    List<Ticket> findAllBySubjectOriginalIsNull(Pageable pageable);
    List<Ticket> findAllByCustomerRefOriginalIsNullAndCustomerRefIsNotNull(Pageable pageable);

    @Query("""
            select t from Ticket t
            where t.tenantId = :tenantId
              and (:status is null or t.status = :status)
              and (:priority is null or t.priority = :priority)
            """)
    Page<Ticket> findTenantTickets(
            @Param("tenantId") UUID tenantId,
            @Param("status") TicketStatus status,
            @Param("priority") Priority priority,
            Pageable pageable);

    Page<Ticket> findByTenantIdAndCreatedBy(
            UUID tenantId, UUID createdBy, Pageable pageable);

    long countByTenantIdAndAssignedAgentId(UUID tenantId, UUID agentId);

    long countByTenantIdAndAssignedAgentIdAndStatusIn(
            UUID tenantId, UUID agentId, List<TicketStatus> statuses);

    @Modifying
    @Query("""
            update Ticket t
            set t.status = com.triageiq.ticket.TicketStatus.MANUAL_QUEUE,
                t.priority = coalesce(t.priority, com.triageiq.ticket.Priority.P2),
                t.updatedAt = CURRENT_TIMESTAMP
            where t.tenantId = :tenantId and t.id = :ticketId
            """)
    int markManualQueue(
            @Param("tenantId") UUID tenantId, @Param("ticketId") UUID ticketId);
}
