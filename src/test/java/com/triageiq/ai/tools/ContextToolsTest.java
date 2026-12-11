package com.triageiq.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

class ContextToolsTest {
    @Test
    void orderToolUsesOnlyServerToolContext() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        RefundRepository refundRepository = mock(RefundRepository.class);
        UUID tenantId = UUID.randomUUID();

        ToolEntities.Order order = mock(ToolEntities.Order.class);
        when(order.status()).thenReturn("SHIPPED");
        when(order.currency()).thenReturn("INR");
        when(order.amountMinor()).thenReturn(149900L);
        when(orderRepository.findByTenantIdAndCustomerRefAndOrderRef(
                eq(tenantId), eq("customer-1"), eq("ORD-0001")))
                .thenReturn(Optional.of(order));

        ContextTools tools = new ContextTools(orderRepository, refundRepository);
        ToolContext context = new ToolContext(Map.of(
                ContextTools.TENANT_ID, tenantId,
                ContextTools.CUSTOMER_REF, "customer-1"));

        String result = tools.getOrderStatus("ORD-0001", context);

        assertThat(result).contains("SHIPPED").contains("149900");
    }

    @Test
    void orderToolRejectsMissingServerContext() {
        ContextTools tools = new ContextTools(
                mock(OrderRepository.class), mock(RefundRepository.class));

        assertThatThrownBy(() -> tools.getOrderStatus(
                "ORD-0001", new ToolContext(Map.of())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resetEligibilityDoesNotAcceptLLMArguments() {
        ContextTools tools = new ContextTools(
                mock(OrderRepository.class), mock(RefundRepository.class));
        ToolContext context = new ToolContext(Map.of(
                ContextTools.TENANT_ID, UUID.randomUUID(),
                ContextTools.CUSTOMER_REF, "customer-1"));

        assertThat(toString(tools.checkResetEligibility(context)))
                .contains("eligible");
    }

    private String toString(String value) {
        return value;
    }
}
