package com.triageiq.security;

import java.util.Optional;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {
    @Query(value = """
            select u.*
            from users u
            join tenants t on t.id = u.tenant_id
            where t.slug = :tenantSlug
              and lower(u.email) = lower(:email)
              and u.active = true
              and u.email_verified = true
              and t.active = true
            """, nativeQuery = true)
    Optional<User> findActiveByTenantSlugAndEmail(
            @Param("tenantSlug") String tenantSlug, @Param("email") String email);
    Optional<User> findByTenantIdAndIdAndRoleIgnoreCaseAndActiveTrue(
            UUID tenantId, UUID id, String role);
    Optional<User> findByTenantIdAndId(UUID tenantId, UUID id);
    @Query(value = """
            select u.*
            from users u
            join tenants t on t.id = u.tenant_id
            where u.tenant_id = :tenantId
              and u.id = :userId
              and u.active = true
              and u.email_verified = true
              and t.active = true
            """, nativeQuery = true)
    Optional<User> findEnabledByTenantIdAndId(
            @Param("tenantId") UUID tenantId, @Param("userId") UUID userId);
    Optional<User> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
    List<User> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<User> findByTenantIdAndRoleIgnoreCaseAndActiveTrue(UUID tenantId, String role);
    boolean existsByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
}
