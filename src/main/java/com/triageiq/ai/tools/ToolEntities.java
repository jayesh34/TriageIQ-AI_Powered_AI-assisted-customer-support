package com.triageiq.ai.tools;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

final class ToolEntities {
    private ToolEntities() {}

    @Entity
    @Table(name = "orders")
    public static class Order {
        @Id
        private UUID id;
        @Column(name = "tenant_id", nullable = false)
        private UUID tenantId;
        @Column(name = "order_ref", nullable = false)
        private String orderRef;
        @Column(name = "customer_ref", nullable = false)
        private String customerRef;
        @Column(nullable = false)
        private String status;
        @Column(name = "amount_minor")
        private Long amountMinor;
        private String currency;

        protected Order() {}

        public String status() { return status; }
        public Long amountMinor() { return amountMinor; }
        public String currency() { return currency; }
    }

    @Entity
    @Table(name = "refunds")
    public static class Refund {
        @Id
        private UUID id;
        @Column(name = "tenant_id", nullable = false)
        private UUID tenantId;
        @Column(name = "order_ref", nullable = false)
        private String orderRef;
        @Column(name = "customer_ref", nullable = false)
        private String customerRef;
        @Column(nullable = false)
        private String status;
        @Column(name = "amount_minor")
        private Long amountMinor;
        private String currency;
        @Column(name = "updated_at")
        private Instant updatedAt;

        protected Refund() {}

        public String status() { return status; }
        public Long amountMinor() { return amountMinor; }
        public String currency() { return currency; }
    }
}
