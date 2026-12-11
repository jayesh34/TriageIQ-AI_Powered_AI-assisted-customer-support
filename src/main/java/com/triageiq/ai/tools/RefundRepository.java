package com.triageiq.ai.tools;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository
        extends JpaRepository<ToolEntities.Refund, UUID> {
    Optional<ToolEntities.Refund> findByTenantIdAndCustomerRefAndOrderRef(
            UUID tenantId, String customerRef, String orderRef);
}
