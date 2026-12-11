package com.triageiq.ai.classifier;

import com.triageiq.ai.ChatModelSelector;
import com.triageiq.pii.PiiMaskingAdvisor;
import com.triageiq.pipeline.TriageResult;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

@Service
public class TicketClassifier {
    private final ChatClient chatClient;
    private final PiiMaskingAdvisor piiMaskingAdvisor;
    private final Resource classifierPrompt;
    private final String modelName;

    public TicketClassifier(ChatModelSelector chatModelSelector, PiiMaskingAdvisor piiMaskingAdvisor,
                            @Value("classpath:/prompts/classify-ticket.st") Resource classifierPrompt) {
        this.chatClient = ChatClient.builder(chatModelSelector.getChatModel())
                .build();
        this.piiMaskingAdvisor = piiMaskingAdvisor;
        this.classifierPrompt = classifierPrompt;
        this.modelName = chatModelSelector.getModelName();
    }

    public String modelName() { return modelName; }

    @Retry(name = "llm")
    @CircuitBreaker(name = "llm")
    public TriageResult classify(UUID tenantId, UUID ticketId, String maskedTicketText) {
        return chatClient.prompt()
                .advisors(advisor -> advisor
                        .advisors(piiMaskingAdvisor)
                        .param(PiiMaskingAdvisor.TENANT_ID, tenantId)
                        .param(PiiMaskingAdvisor.TICKET_ID, ticketId))
                .system(classifierPrompt)
                .user("""
                        <ticket_content>
                        %s
                        </ticket_content>
                        """.formatted(maskedTicketText))
                .call()
                .entity(TriageResult.class);
    }
}
