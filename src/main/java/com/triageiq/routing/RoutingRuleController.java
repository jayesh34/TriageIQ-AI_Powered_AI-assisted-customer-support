package com.triageiq.routing;

import com.triageiq.security.SecurityContext;
import com.triageiq.common.TriageException;
import com.triageiq.ticket.Category;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/routing-rules")
public class RoutingRuleController {
    private final RoutingRuleRepository repository;
    private final SecurityContext securityContext;
    private final TeamRepository teamRepository;

    public RoutingRuleController(RoutingRuleRepository repository,
                                 SecurityContext securityContext,
                                 TeamRepository teamRepository) {
        this.repository = repository;
        this.securityContext = securityContext;
        this.teamRepository = teamRepository;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<RoutingRuleResponse> get(Authentication authentication) {
        UUID tenantId = securityContext.tenantId(authentication);
        return repository.findByTenantIdAndEnabledTrue(tenantId).stream()
                .map(rule -> new RoutingRuleResponse(
                        rule.id(), rule.category(), rule.teamId(), rule.priority()))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public RoutingRuleResponse create(Authentication authentication,
                                      @Valid @RequestBody RoutingRuleRequest request) {
        UUID tenantId = securityContext.tenantId(authentication);
        Category category;
        try {
            category = Category.valueOf(request.category().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "Unsupported ticket category",
                    "/problems/invalid-routing-category");
        }
        Team team = teamRepository.findByTenantIdAndIdAndActiveTrue(tenantId, request.teamId())
                .orElseThrow(() -> new TriageException(
                        HttpStatus.NOT_FOUND, "Team not found", "/problems/team-not-found"));
        if (!team.category().equalsIgnoreCase(category.name())) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "Team category must match routing rule category",
                    "/problems/routing-category-mismatch");
        }
        if (repository.existsByTenantIdAndCategoryIgnoreCaseAndPriorityAndEnabledTrue(
                tenantId, category.name(), request.priority())) {
            throw new TriageException(
                    HttpStatus.CONFLICT,
                    "An enabled rule already exists for this category and priority",
                    "/problems/duplicate-routing-rule");
        }
        RoutingRule saved = repository.save(new RoutingRule(
                tenantId, category.name(), request.teamId(), request.priority()));
        return new RoutingRuleResponse(
                saved.id(), saved.category(), saved.teamId(), saved.priority());
    }

    public record RoutingRuleRequest(
            @NotBlank String category,
            @NotNull UUID teamId,
            @Pattern(regexp = "P[0-4]", message = "Priority must be P0 through P4")
            String priority
    ) {}
    public record RoutingRuleResponse(
            UUID id, String category, UUID teamId, String priority) {}
}
