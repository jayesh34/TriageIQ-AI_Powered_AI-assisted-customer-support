package com.triageiq.ai.rag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RagService {
    private final VectorStore vectorStore;
    private final Chunker chunker;
    private final RagProperties properties;

    public RagService(VectorStore vectorStore, Chunker chunker, RagProperties properties) {
        this.vectorStore = vectorStore;
        this.chunker = chunker;
        this.properties = properties;
    }

    @Transactional
    public void ingestFaq(UUID tenantId, UUID documentId, String title,
                          String sourceType, String text) {
        List<String> chunks = chunker.chunk(text);
        List<Document> documents = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("tenant_id", tenantId.toString());
            metadata.put("document_id", documentId.toString());
            metadata.put("title", title);
            metadata.put("source_type", sourceType);
            metadata.put("chunk_index", i);
            String vectorId = UUID.nameUUIDFromBytes(
                    (documentId + ":" + i).getBytes(StandardCharsets.UTF_8)).toString();
            documents.add(new Document(vectorId, chunk, metadata));
        }
        if (!documents.isEmpty()) {
            vectorStore.add(documents);
        }
    }

    public void ingestResolvedTicket(UUID tenantId, UUID ticketId,
                                     String maskedSubjectAndBody) {
        ingestFaq(tenantId, ticketId, "Resolved ticket " + ticketId,
                "RESOLVED_TICKET", maskedSubjectAndBody);
    }

    public List<Document> retrieve(UUID tenantId, String maskedQuery) {
        Filter.Expression tenantFilter = new Filter.Expression(
                Filter.ExpressionType.EQ,
                new Filter.Key("tenant_id"),
                new Filter.Value(tenantId.toString()));
        SearchRequest request = SearchRequest.builder()
                .query(maskedQuery)
                .topK(properties.topK())
                .similarityThreshold(properties.threshold())
                .filterExpression(tenantFilter)
                .build();
        return vectorStore.similaritySearch(request);
    }

    public String extractPdfText(byte[] pdfBytes) {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            return new PDFTextStripper().getText(document);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unable to read uploaded PDF", exception);
        }
    }
}
