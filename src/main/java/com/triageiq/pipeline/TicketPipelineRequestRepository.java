package com.triageiq.pipeline;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TicketPipelineRequestRepository
        extends JpaRepository<TicketPipelineRequest, UUID> {
    @Query(value = """
            select *
            from ticket_pipeline_requests
            where status = 'PENDING'
               or (status = 'RETRY' and next_attempt_at <= now())
               or (status = 'PROCESSING' and next_attempt_at <= now())
            order by created_at
            limit 1
            for update skip locked
            """, nativeQuery = true)
    Optional<TicketPipelineRequest> claimNextReady();
}
