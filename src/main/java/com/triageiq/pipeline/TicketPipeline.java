package com.triageiq.pipeline;

import com.triageiq.ai.classifier.TicketClassifier;
import com.triageiq.ai.draft.DraftGenerationService;
import com.triageiq.ai.rag.RagProperties;
import com.triageiq.ai.rag.RagService;
import com.triageiq.audit.AuditService;
import com.triageiq.pii.PiiOutputScanner;
import com.triageiq.routing.P0AlertService;
import com.triageiq.routing.RuleEngine;
import com.triageiq.routing.RoutingEngine;
import com.triageiq.ticket.Priority;
import com.triageiq.ticket.Ticket;
import com.triageiq.ticket.TicketAiResult;
import com.triageiq.ticket.TicketAiResultRepository;
import com.triageiq.ticket.TicketRepository;
import com.triageiq.ticket.TicketStatus;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketPipeline {
    private static final Logger log = LoggerFactory.getLogger(TicketPipeline.class);

    private final TicketRepository ticketRepository;
    private final TicketAiResultRepository aiResultRepository;
    private final TicketClassifier classifier;
    private final RuleEngine ruleEngine;
    private final AuditService auditService;
    private final RagService ragService;
    private final DraftGenerationService draftGenerationService;
    private final P0AlertService p0AlertService;
    private final RoutingEngine routingEngine;
    private final PiiOutputScanner outputScanner;
    private final RagProperties ragProperties;
    private final MeterRegistry meterRegistry;
    private final double draftMinConfidence;

    public TicketPipeline(TicketRepository ticketRepository,
                          TicketAiResultRepository aiResultRepository,
                          TicketClassifier classifier,
                          RuleEngine ruleEngine,
                          AuditService auditService,
                          RagService ragService,
                          DraftGenerationService draftGenerationService,
                          P0AlertService p0AlertService,
                          RoutingEngine routingEngine,
                          PiiOutputScanner outputScanner,
                          RagProperties ragProperties,
                          MeterRegistry meterRegistry,
                          @Value("${triageiq.triage.draft-min-confidence:0.6}")
                          double draftMinConfidence) {
        this.ticketRepository = ticketRepository;
        this.aiResultRepository = aiResultRepository;
        this.classifier = classifier;
        this.ruleEngine = ruleEngine;
        this.auditService = auditService;
        this.ragService = ragService;
        this.draftGenerationService = draftGenerationService;
        this.p0AlertService = p0AlertService;
        this.routingEngine = routingEngine;
        this.outputScanner = outputScanner;
        this.ragProperties = ragProperties;
        this.meterRegistry = meterRegistry;
        this.draftMinConfidence = draftMinConfidence;
    }

    @Transactional
    public void process(UUID tenantId, UUID ticketId) {
        Ticket ticket = ticketRepository.findByTenantIdAndIdForUpdate(tenantId, ticketId)
                .orElseThrow(() -> new IllegalStateException("Ticket disappeared during triage"));
        if (ticket.status() != TicketStatus.TRIAGING) {
            return;
        }
        long started = System.nanoTime();
        try {
            TriageResult result = classifier.classify(
                    tenantId, ticketId, ticket.bodyMasked());
            long latencyMs = (System.nanoTime() - started) / 1_000_000;
            RuleEngine.RuleDecision decision = ruleEngine.evaluate(
                    result, ticket.bodyMasked());

            UUID teamId = routingEngine.teamForCategory(
                    tenantId, result.category().name(), decision.priority());
            UUID agentId = routingEngine.leastLoadedAgent(tenantId);
            boolean ragMatch = ragService.retrieve(
                    tenantId, ticket.bodyMasked()).stream()
                    .findFirst()
                    .filter(document -> document.getScore() != null
                            && document.getScore() >= ragProperties.threshold())
                    .isPresent();
            boolean draftEligible = !decision.manualQueue()
                    && result.standardIssue()
                    && result.confidence() >= draftMinConfidence
                    && ragMatch;

            TicketStatus status;
            if (decision.manualQueue()) {
                status = TicketStatus.MANUAL_QUEUE;
            } else if (draftEligible) {
                status = TicketStatus.DRAFT_READY;
            } else {
                status = TicketStatus.ROUTED;
            }

            ticket.applyTriage(new Ticket.TriageFields(
                    status,
                    decision.priority(),
                    result.category(),
                    result.sentiment(),
                    result.urgencyScore(),
                    result.confidence(),
                    teamId,
                    agentId));
            ticketRepository.save(ticket);

            aiResultRepository.save(new TicketAiResult(
                    tenantId, ticketId, classifier.modelName(), ticket.bodyMasked(),
                    safeOutput(result), result.confidence(), latencyMs,
                    null, null, safeOutput(result)));
            if (draftEligible) {
                draftGenerationService.generate(ticket);
            }
            if (decision.priority() == Priority.P0) {
                p0AlertService.alert(tenantId, ticketId, ticket.subject());
            }
            auditService.record(tenantId, ticket.createdBy(), ticketId,
                    "AI_TRIAGE_COMPLETED",
                    Map.of(
                            "model", classifier.modelName(),
                            "maskedInput", ticket.bodyMasked(),
                            "output", safeOutput(result),
                            "latencyMs", latencyMs,
                            "priority", decision.priority().name(),
                            "confidence", result.confidence()));
            meterRegistry.counter(
                    "triageiq.ticket.triage", "outcome", "completed").increment();
            meterRegistry.timer(
                    "triageiq.llm.classification", "model", classifier.modelName())
                    .record(latencyMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException exception) {
            log.warn("Ticket triage failed safely (type={})",
                    exception.getClass().getSimpleName());
            meterRegistry.counter(
                    "triageiq.ticket.triage", "outcome", "failed").increment();
            throw exception;
        }
    }

    private String safeOutput(TriageResult result) {
        return outputScanner.scanAndRedact(result.reasoning());
    }
}
