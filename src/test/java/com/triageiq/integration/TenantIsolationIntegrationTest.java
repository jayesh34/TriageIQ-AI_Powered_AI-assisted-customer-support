package com.triageiq.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageiq.ticket.Ticket;
import com.triageiq.ticket.TicketRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TenantIsolationIntegrationTest {
    @SuppressWarnings("resource")
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16"));

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void ticketLookupCannotCrossTenantBoundary() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID createdBy = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO tenants (id, name, slug) VALUES (?, ?, ?)",
                tenantA, "Tenant A", "tenant-" + tenantA);
        jdbcTemplate.update(
                """
                INSERT INTO users (id, tenant_id, email, password_hash, full_name, role)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                createdBy, tenantA, "agent-" + createdBy + "@test.local",
                "unused-test-hash", "Test Agent", "AGENT");
        Ticket ticket = new Ticket(
                tenantA, createdBy, "customer-a", new byte[16],
                null, null, "Tenant A ticket", new byte[16], new byte[16],
                "masked tenant A text");
        Ticket saved = ticketRepository.saveAndFlush(ticket);

        assertThat(ticketRepository.findByTenantIdAndId(tenantA, saved.id()))
                .isPresent();
        assertThat(ticketRepository.findByTenantIdAndId(tenantB, saved.id()))
                .isEmpty();
    }
}
