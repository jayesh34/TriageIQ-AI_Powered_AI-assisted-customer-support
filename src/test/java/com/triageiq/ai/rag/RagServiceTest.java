package com.triageiq.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

class RagServiceTest {
    @Test
    void retrievalIsTenantFilteredAndUsesConfiguredLimits() {
        VectorStore vectorStore = mock(VectorStore.class);
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(
                        new Document("chunk", java.util.Map.of("tenant_id", "tenant-a"))));
        RagService service = new RagService(
                vectorStore, new Chunker(), new RagProperties(5, 0.7));
        UUID tenantId = UUID.randomUUID();

        List<Document> results = service.retrieve(tenantId, "refund status");

        assertThat(results).hasSize(1);
        org.mockito.ArgumentCaptor<SearchRequest> captor =
                org.mockito.ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        SearchRequest request = captor.getValue();
        assertThat(request.getTopK()).isEqualTo(5);
        assertThat(request.getSimilarityThreshold()).isEqualTo(0.7);
        assertThat(request.getFilterExpression()).isNotNull();
        assertThat(request.getFilterExpression().toString())
                .contains("tenant_id");
        assertThat(request.getFilterExpression().toString())
                .contains(tenantId.toString());
    }

    @Test
    void ingestionAddsTenantAndDocumentMetadata() {
        VectorStore vectorStore = mock(VectorStore.class);
        RagService service = new RagService(
                vectorStore, new Chunker(), new RagProperties(5, 0.7));
        UUID tenantId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();

        service.ingestFaq(tenantId, documentId, "Refund FAQ", "FAQ",
                "Approved refunds take five to seven business days.");
        service.ingestFaq(tenantId, documentId, "Refund FAQ", "FAQ",
                "Approved refunds take five to seven business days.");

        org.mockito.ArgumentCaptor<List<Document>> captor =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vectorStore, org.mockito.Mockito.times(2)).add(captor.capture());
        Document document = captor.getAllValues().getFirst().getFirst();
        Document repeatedDocument = captor.getAllValues().get(1).getFirst();
        assertThat(UUID.fromString(document.getId())).isNotNull();
        assertThat(repeatedDocument.getId()).isEqualTo(document.getId());
        assertThat(document.getMetadata())
                .containsEntry("tenant_id", tenantId.toString())
                .containsEntry("document_id", documentId.toString())
                .containsEntry("title", "Refund FAQ")
                .containsEntry("source_type", "FAQ");
    }
}
