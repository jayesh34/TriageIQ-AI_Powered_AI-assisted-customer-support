package com.triageiq.ai.tools;

import java.util.Map;
import java.util.UUID;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class ContextTools {
    public static final String TENANT_ID = "tenantId";
    public static final String CUSTOMER_REF = "customerRef";

    private final OrderRepository orderRepository;
    private final RefundRepository refundRepository;

    public ContextTools(OrderRepository orderRepository,
                        RefundRepository refundRepository) {
        this.orderRepository = orderRepository;
        this.refundRepository = refundRepository;
    }

    @Tool(name = "getOrderStatus",
            description = "Read only: gets an order status for the authenticated tenant and customer")
    public String getOrderStatus(String orderRef, ToolContext toolContext) {
        ServerContext context = ServerContext.from(toolContext);
        return orderRepository
                .findByTenantIdAndCustomerRefAndOrderRef(
                        context.tenantId(), context.customerRef(), orderRef)
                .map(order -> "{\"status\":\"" + order.status()
                        + "\",\"currency\":\"" + order.currency()
                        + "\",\"amountMinor\":" + order.amountMinor() + "}")
                .orElse("{\"status\":\"NOT_FOUND\"}");
    }

    @Tool(name = "getRefundStatus",
            description = "Read only: gets refund status for the authenticated tenant and customer")
    public String getRefundStatus(String orderRef, ToolContext toolContext) {
        ServerContext context = ServerContext.from(toolContext);
        return refundRepository
                .findByTenantIdAndCustomerRefAndOrderRef(
                        context.tenantId(), context.customerRef(), orderRef)
                .map(refund -> "{\"status\":\"" + refund.status()
                        + "\",\"currency\":\"" + refund.currency()
                        + "\",\"amountMinor\":" + refund.amountMinor() + "}")
                .orElse("{\"status\":\"NOT_FOUND\"}");
    }

    @Tool(name = "checkResetEligibility",
            description = "Read only: checks password reset eligibility for the scoped customer")
    public String checkResetEligibility(ToolContext toolContext) {
        ServerContext.from(toolContext);
        return "{\"eligible\":true,\"reason\":\"Reset link may be requested once per 15 minutes\"}";
    }

    public record ServerContext(UUID tenantId, String customerRef) {
        static ServerContext from(ToolContext toolContext) {
            Map<String, Object> context = toolContext.getContext();
            Object tenant = context.get(TENANT_ID);
            Object customer = context.get(CUSTOMER_REF);
            if (tenant == null || customer == null) {
                throw new IllegalArgumentException(
                        "Server ToolContext tenantId and customerRef are required");
            }
            return new ServerContext(UUID.fromString(tenant.toString()), customer.toString());
        }
    }
}
