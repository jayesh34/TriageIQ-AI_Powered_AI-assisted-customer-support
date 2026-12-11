package com.triageiq.knowledge;

import com.triageiq.ai.rag.RagService;
import com.triageiq.pii.PiiOutputScanner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class KnowledgeVectorReindexer implements ApplicationRunner {
    private final KnowledgeDocRepository repository;
    private final RagService ragService;
    private final PiiOutputScanner outputScanner;

    public KnowledgeVectorReindexer(KnowledgeDocRepository repository,
                                    RagService ragService,
                                    PiiOutputScanner outputScanner) {
        this.repository = repository;
        this.ragService = ragService;
        this.outputScanner = outputScanner;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (KnowledgeDoc doc : repository.findAllByActiveTrueAndIndexedFalse()) {
            String safeTitle = outputScanner.scanAndRedact(doc.title());
            String safeSourceUri = outputScanner.scanAndRedact(doc.sourceUri());
            String safeContent = outputScanner.scanAndRedact(doc.content());
            doc.sanitizeSensitiveFields(safeTitle, safeSourceUri, safeContent);
            ragService.ingestFaq(doc.tenantId(), doc.id(), safeTitle,
                    doc.sourceType(), safeContent);
            doc.markIndexed();
        }
    }
}
