package com.triageiq.routing;

import com.triageiq.security.User;
import com.triageiq.security.UserRepository;
import com.triageiq.ticket.Priority;
import com.triageiq.ticket.TicketRepository;
import com.triageiq.ticket.TicketStatus;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class RoutingEngine {
    private static final List<TicketStatus> ACTIVE_STATUSES = List.of(
            TicketStatus.TRIAGING,
            TicketStatus.DRAFT_READY,
            TicketStatus.APPROVED,
            TicketStatus.ROUTED,
            TicketStatus.MANUAL_QUEUE);

    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final RoutingRuleRepository routingRuleRepository;
    private final TeamRepository teamRepository;

    public RoutingEngine(UserRepository userRepository,
                         TicketRepository ticketRepository,
                         RoutingRuleRepository routingRuleRepository,
                         TeamRepository teamRepository) {
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.routingRuleRepository = routingRuleRepository;
        this.teamRepository = teamRepository;
    }

    public UUID teamForCategory(UUID tenantId, String category, Priority priority) {
        List<RoutingRule> matchingRules = routingRuleRepository
                .findByTenantIdAndCategoryIgnoreCaseAndEnabledTrue(tenantId, category);
        UUID routedTeamId = matchingRules.stream()
                .filter(rule -> priority.name().equalsIgnoreCase(rule.priority()))
                .map(RoutingRule::teamId)
                .findFirst()
                .orElseGet(() -> matchingRules.stream()
                        .filter(rule -> rule.priority() == null || rule.priority().isBlank())
                        .map(RoutingRule::teamId)
                        .findFirst()
                        .orElse(null));
        if (routedTeamId != null
                && teamRepository.findByTenantIdAndIdAndActiveTrue(tenantId, routedTeamId)
                        .isPresent()) {
            return routedTeamId;
        }
        return teamRepository.findByTenantIdAndCategoryIgnoreCaseAndActiveTrue(tenantId, category)
                .stream()
                .map(Team::id)
                .findFirst()
                .orElse(null);
    }

    public UUID leastLoadedAgent(UUID tenantId) {
        return userRepository
                .findByTenantIdAndRoleIgnoreCaseAndActiveTrue(tenantId, "AGENT")
                .stream()
                .min(Comparator.comparingLong(agent ->
                        ticketRepository.countByTenantIdAndAssignedAgentIdAndStatusIn(
                                tenantId, agent.id(), ACTIVE_STATUSES)))
                .map(User::id)
                .orElse(null);
    }
}
