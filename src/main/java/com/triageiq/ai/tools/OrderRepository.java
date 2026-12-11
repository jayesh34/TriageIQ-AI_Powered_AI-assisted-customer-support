package com.triageiq.ai.tools;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository
        extends JpaRepository<ToolEntities.Order, UUID> {
    Optional<ToolEntities.Order> findByTenantIdAndCustomerRefAndOrderRef(
            UUID tenantId, String customerRef, String orderRef);
}
