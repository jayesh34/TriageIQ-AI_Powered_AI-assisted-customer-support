package com.triageiq.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.ai.rag.RagService;
import com.triageiq.pii.PiiDetector;
import com.triageiq.pii.PiiOutputScanner;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;

class KnowledgeVectorReindexerTest {
    @Test
    void reindexesUnindexedDocumentsAndScrubsExistingPii() {
        KnowledgeDocRepository repository = mock(KnowledgeDocRepository.class);
        RagService ragService = mock(RagService.class);
        KnowledgeDoc doc = new KnowledgeDoc(
                UUID.randomUUID(), "Refund FAQ", "FAQ", null,
                "Email jane@example.com for assistance.");
        when(repository.findAllByActiveTrueAndIndexedFalse()).thenReturn(List.of(doc));

        new KnowledgeVectorReindexer(
                repository, ragService, new PiiOutputScanner(new PiiDetector()))
                .run(mock(ApplicationArguments.class));

        verify(ragService).ingestFaq(doc.tenantId(), doc.id(), doc.title(),
                doc.sourceType(), "Email <EMAIL_REDACTED> for assistance.");
        assertThat(doc.content()).doesNotContain("jane@example.com");
        assertThat(doc.indexed()).isTrue();
    }
}
