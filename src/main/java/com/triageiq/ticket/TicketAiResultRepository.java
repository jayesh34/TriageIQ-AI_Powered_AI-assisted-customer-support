package com.triageiq.ticket;

import java.util.UUID;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketAiResultRepository extends JpaRepository<TicketAiResult, UUID> {
    List<TicketAiResult> findAllByPiiScrubbedFalse(Pageable pageable);
}
