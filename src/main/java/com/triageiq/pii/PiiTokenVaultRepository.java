package com.triageiq.pii;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PiiTokenVaultRepository extends JpaRepository<PiiTokenVault, UUID> {
    Optional<PiiTokenVault> findByTenantIdAndTicketIdAndTokenAndExpiresAtAfter(
            UUID tenantId, UUID ticketId, String token, Instant now);

    @Modifying
    @Query("delete from PiiTokenVault token where token.expiresAt <= :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
