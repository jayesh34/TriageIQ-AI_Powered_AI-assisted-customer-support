package com.triageiq.ai.draft;

import com.triageiq.ai.ChatModelSelector;
import com.triageiq.ai.rag.RagService;
import com.triageiq.ai.tools.ContextTools;
import com.triageiq.pii.PiiMaskingAdvisor;
import com.triageiq.pii.PiiOutputScanner;
import com.triageiq.pii.AesGcmEncryptor;
import com.triageiq.pii.PiiMaskingService;
import com.triageiq.ticket.DraftReply;
import com.triageiq.ticket.DraftReplyRepository;
import com.triageiq.ticket.ReplyDelivery;
import com.triageiq.ticket.ReplyDeliveryRepository;
import com.triageiq.ticket.ReplyDeliveryType;
import com.triageiq.ticket.Ticket;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.core.io.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ai.tool.ToolCallbacks;

@Service
public class DraftGenerationService {
    private final ChatClient chatClient;
    private final PiiMaskingAdvisor piiAdvisor;
    private final PiiOutputScanner outputScanner;
    private final RagService ragService;
    private final DraftReplyRepository draftRepository;
    private final ContextTools contextTools;
    private final AesGcmEncryptor encryptor;
    private final PiiMaskingService maskingService;
    private final ReplyDeliveryRepository replyDeliveries;
    private final boolean autoReplyEnabled;
    private final boolean emailDeliveryEnabled;
    private final Resource draftPrompt;

    public DraftGenerationService(ChatModelSelector chatModelSelector,
                                  PiiMaskingAdvisor piiAdvisor,
                                  PiiOutputScanner outputScanner,
                                  RagService ragService,
                                  DraftReplyRepository draftRepository,
                                  ContextTools contextTools,
                                  AesGcmEncryptor encryptor,
                                  PiiMaskingService maskingService,
                                  ReplyDeliveryRepository replyDeliveries,
                                  @Value("${triageiq.delivery.email.auto-reply-enabled:false}")
                                  boolean autoReplyEnabled,
                                  @Value("${triageiq.delivery.email.enabled:false}")
                                  boolean emailDeliveryEnabled,
                                  @Value("classpath:/prompts/draft-reply.st") Resource draftPrompt) {
        this.chatClient = ChatClient.builder(chatModelSelector.getChatModel()).build();
        this.piiAdvisor = piiAdvisor;
        this.outputScanner = outputScanner;
        this.ragService = ragService;
        this.draftRepository = draftRepository;
        this.contextTools = contextTools;
        this.encryptor = encryptor;
        this.maskingService = maskingService;
        this.replyDeliveries = replyDeliveries;
        this.autoReplyEnabled = autoReplyEnabled;
        this.emailDeliveryEnabled = emailDeliveryEnabled;
        this.draftPrompt = draftPrompt;
    }

    @Transactional
    public DraftReply generate(Ticket ticket) {
        List<Document> faqMatches = ragService.retrieve(
                ticket.tenantId(), ticket.bodyMasked());
        String context = faqMatches.stream()
                .map(document -> "[citation:" + document.getId() + "] "
                        + document.getText())
                .reduce("", (left, right) -> left + "\n" + right);

        String draft = chatClient.prompt()
                .advisors(advisor -> advisor
                        .advisors(piiAdvisor)
                        .param(PiiMaskingAdvisor.TENANT_ID, ticket.tenantId())
                        .param(PiiMaskingAdvisor.TICKET_ID, ticket.id()))
                .toolContext(Map.of(
                        ContextTools.TENANT_ID, ticket.tenantId().toString(),
                        ContextTools.CUSTOMER_REF, ticket.customerRef() == null
                                ? "" : encryptor.decrypt(ticket.customerRefOriginal())))
                .tools(ToolCallbacks.from(contextTools))
                .system(draftPrompt)
                .user("<ticket_content>%s</ticket_content>\n<citations>%s</citations>"
                        .formatted(ticket.bodyMasked(), context))
                .call()
                .content();

        String maskedSafeDraft = outputScanner.scanAndRedact(draft);
        DraftReply saved = draftRepository.save(
                new DraftReply(ticket.tenantId(), ticket.id(), maskedSafeDraft));
        if (autoReplyEnabled && emailDeliveryEnabled
                && ticket.customerEmailOriginal() != null) {
            String reply = maskingService.unmask(
                    ticket.tenantId(), ticket.id(), maskedSafeDraft);
            saved.approve(null, encryptor.encrypt(reply));
            saved = draftRepository.save(saved);
            replyDeliveries.save(new ReplyDelivery(
                    ticket.tenantId(), ticket.id(), saved.id(),
                    ReplyDeliveryType.AI_AUTO_REPLY));
        }
        ticket.setStatus(com.triageiq.ticket.TicketStatus.DRAFT_READY);
        return saved;
    }
}
