package com.triageiq.routing;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutingRuleRepository extends JpaRepository<RoutingRule, UUID> {
    List<RoutingRule> findByTenantIdAndEnabledTrue(UUID tenantId);
    List<RoutingRule> findByTenantIdAndCategoryIgnoreCaseAndEnabledTrue(
            UUID tenantId, String category);
    boolean existsByTenantIdAndCategoryIgnoreCaseAndPriorityAndEnabledTrue(
            UUID tenantId, String category, String priority);
}
