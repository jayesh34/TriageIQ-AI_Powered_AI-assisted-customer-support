package com.triageiq.pii;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisedResponse;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.stereotype.Component;

@Component
public class PiiMaskingAdvisor implements BaseAdvisor {
    public static final String TENANT_ID = "tenantId";
    public static final String TICKET_ID = "ticketId";

    private final PiiMaskingService maskingService;
    private final PiiOutputScanner outputScanner;

    public PiiMaskingAdvisor(PiiMaskingService maskingService, PiiOutputScanner outputScanner) {
        this.maskingService = maskingService;
        this.outputScanner = outputScanner;
    }

    @Override
    public AdvisedRequest before(AdvisedRequest request) {
        UUID tenantId = (UUID) request.adviseContext().get(TENANT_ID);
        UUID ticketId = (UUID) request.adviseContext().get(TICKET_ID);
        if (tenantId == null || ticketId == null) {
            throw new IllegalStateException("tenantId and ticketId are required for every masked LLM call");
        }

        String maskedUser = maskingService.mask(tenantId, ticketId, request.userText()).maskedText();
        String maskedSystem = maskingService.mask(tenantId, ticketId, request.systemText()).maskedText();

        List<Message> maskedMessages = new ArrayList<>();
        for (Message message : request.messages()) {
            String maskedContent = maskingService.mask(tenantId, ticketId, message.getText()).maskedText();
            if (message instanceof SystemMessage) {
                maskedMessages.add(new SystemMessage(maskedContent));
            } else if (message instanceof UserMessage) {
                maskedMessages.add(new UserMessage(maskedContent));
            } else {
                maskedMessages.add(message);
            }
        }

        Map<String, Object> maskedParams = new LinkedHashMap<>(request.userParams());
        maskedParams.replaceAll((key, value) ->
                value instanceof String text
                        ? maskingService.mask(tenantId, ticketId, text).maskedText()
                        : value);

        return AdvisedRequest.from(request)
                .userText(maskedUser)
                .systemText(maskedSystem)
                .messages(maskedMessages)
                .userParams(maskedParams)
                .build();
    }

    @Override
    public AdvisedResponse after(AdvisedResponse response) {
        ChatResponse original = response.response();
        if (original == null) {
            return response;
        }
        List<Generation> scanned = new ArrayList<>();
        for (Generation generation : original.getResults()) {
            AssistantMessage message = generation.getOutput();
            String safeText = outputScanner.scanAndRedact(message.getText());
            AssistantMessage safeMessage = new AssistantMessage(
                    safeText,
                    message.getMetadata(),
                    message.getToolCalls(),
                    message.getMedia());
            scanned.add(new Generation(safeMessage, generation.getMetadata()));
        }
        ChatResponse safeResponse = new ChatResponse(scanned, original.getMetadata());
        return AdvisedResponse.from(response).response(safeResponse).build();
    }

    @Override
    public int getOrder() {
        return 100;
    }

    @Override
    public String getName() {
        return "pii-masking-advisor";
    }
}
