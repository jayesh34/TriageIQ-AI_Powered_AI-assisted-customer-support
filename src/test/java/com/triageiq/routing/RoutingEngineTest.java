package com.triageiq.routing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.triageiq.security.User;
import com.triageiq.security.UserRepository;
import com.triageiq.ticket.Priority;
import com.triageiq.ticket.TicketRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RoutingEngineTest {
    @Test
    void selectsLeastLoadedAgent() {
        UUID tenantId = UUID.randomUUID();
        UUID busyAgentId = UUID.randomUUID();
        UUID freeAgentId = UUID.randomUUID();
        User busy = mock(User.class);
        User free = mock(User.class);
        when(busy.id()).thenReturn(busyAgentId);
        when(free.id()).thenReturn(freeAgentId);

        UserRepository users = mock(UserRepository.class);
        TicketRepository tickets = mock(TicketRepository.class);
        RoutingRuleRepository rules = mock(RoutingRuleRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        when(users.findByTenantIdAndRoleIgnoreCaseAndActiveTrue(tenantId, "AGENT"))
                .thenReturn(List.of(busy, free));
        when(tickets.countByTenantIdAndAssignedAgentIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(tenantId),
                org.mockito.ArgumentMatchers.eq(busyAgentId),
                org.mockito.ArgumentMatchers.anyList())).thenReturn(5L);
        when(tickets.countByTenantIdAndAssignedAgentIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(tenantId),
                org.mockito.ArgumentMatchers.eq(freeAgentId),
                org.mockito.ArgumentMatchers.anyList())).thenReturn(1L);

        RoutingEngine engine = new RoutingEngine(users, tickets, rules, teams);

        assertThat(engine.leastLoadedAgent(tenantId)).isEqualTo(freeAgentId);
    }

    @Test
    void returnsNullWithoutActiveAgents() {
        UUID tenantId = UUID.randomUUID();
        UserRepository users = mock(UserRepository.class);
        TicketRepository tickets = mock(TicketRepository.class);
        RoutingEngine engine = new RoutingEngine(
                users, tickets, mock(RoutingRuleRepository.class), mock(TeamRepository.class));

        assertThat(engine.leastLoadedAgent(tenantId)).isNull();
    }

    @Test
    void selectsPrioritySpecificTenantRoutingRuleBeforeCategoryDefault() {
        UUID tenantId = UUID.randomUUID();
        UUID defaultTeamId = UUID.randomUUID();
        UUID urgentTeamId = UUID.randomUUID();
        RoutingRule defaultRule = new RoutingRule(tenantId, "PAYMENT", defaultTeamId, null);
        RoutingRule urgentRule = new RoutingRule(tenantId, "PAYMENT", urgentTeamId, "P0");
        RoutingRuleRepository rules = mock(RoutingRuleRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        when(rules.findByTenantIdAndCategoryIgnoreCaseAndEnabledTrue(tenantId, "PAYMENT"))
                .thenReturn(List.of(defaultRule, urgentRule));
        when(teams.findByTenantIdAndIdAndActiveTrue(tenantId, urgentTeamId))
                .thenReturn(Optional.of(mock(Team.class)));

        RoutingEngine engine = new RoutingEngine(
                mock(UserRepository.class), mock(TicketRepository.class), rules, teams);

        assertThat(engine.teamForCategory(tenantId, "PAYMENT", Priority.P0))
                .isEqualTo(urgentTeamId);
    }

    @Test
    void fallsBackToMatchingCategoryTeamWhenNoRoutingRuleExists() {
        UUID tenantId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        Team team = mock(Team.class);
        when(team.id()).thenReturn(teamId);
        RoutingRuleRepository rules = mock(RoutingRuleRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        when(rules.findByTenantIdAndCategoryIgnoreCaseAndEnabledTrue(tenantId, "REFUND"))
                .thenReturn(List.of());
        when(teams.findByTenantIdAndCategoryIgnoreCaseAndActiveTrue(tenantId, "REFUND"))
                .thenReturn(List.of(team));

        RoutingEngine engine = new RoutingEngine(
                mock(UserRepository.class), mock(TicketRepository.class), rules, teams);

        assertThat(engine.teamForCategory(tenantId, "REFUND", Priority.P2)).isEqualTo(teamId);
    }
}
