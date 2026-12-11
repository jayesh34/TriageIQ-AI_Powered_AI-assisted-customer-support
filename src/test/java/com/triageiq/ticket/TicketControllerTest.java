package com.triageiq.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.security.SecurityContext;
import com.triageiq.security.User;
import com.triageiq.security.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class TicketControllerTest {
    private final TicketService tickets = mock(TicketService.class);
    private final SecurityContext securityContext = mock(SecurityContext.class);
    private final UserRepository users = mock(UserRepository.class);
    private final TicketController controller =
            new TicketController(tickets, securityContext, users);

    @Test
    void clientTicketUsesAuthenticatedCustomerEmail() {
        UUID tenantId = UUID.randomUUID();
        User customer = new User(
                tenantId, "customer@example.com", "hash", "Customer", "CLIENT");
        when(securityContext.tenantId(any())).thenReturn(tenantId);
        when(securityContext.userId(any())).thenReturn(customer.id());
        when(users.findByTenantIdAndId(tenantId, customer.id()))
                .thenReturn(Optional.of(customer));
        when(tickets.create(eq(tenantId), eq(customer.id()), any()))
                .thenReturn(new TicketDto.CreatedResponse(UUID.randomUUID(), TicketStatus.TRIAGING));
        var authentication = new UsernamePasswordAuthenticationToken(
                customer.id().toString(), "token",
                List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));

        controller.create(authentication, new TicketDto.CreateRequest(
                "Order issue", "Please help", "order-1", "someone-else@example.com"));

        ArgumentCaptor<TicketDto.CreateRequest> requestCaptor =
                ArgumentCaptor.forClass(TicketDto.CreateRequest.class);
        verify(tickets).create(eq(tenantId), eq(customer.id()), requestCaptor.capture());
        assertThat(requestCaptor.getValue().customerEmail()).isEqualTo(customer.email());
    }
}
