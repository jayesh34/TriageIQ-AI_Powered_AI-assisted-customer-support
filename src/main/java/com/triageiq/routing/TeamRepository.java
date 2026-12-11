package com.triageiq.routing;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, UUID> {
    Optional<Team> findByTenantIdAndIdAndActiveTrue(UUID tenantId, UUID id);
    List<Team> findByTenantIdAndCategoryIgnoreCaseAndActiveTrue(UUID tenantId, String category);
}
