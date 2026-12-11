package com.triageiq.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.ai.rag.RagService;
import com.triageiq.common.TriageException;
import com.triageiq.pii.PiiDetector;
import com.triageiq.pii.PiiOutputScanner;
import com.triageiq.security.SecurityContext;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

class KnowledgeControllerTest {
    private final KnowledgeDocRepository repository = mock(KnowledgeDocRepository.class);
    private final RagService ragService = mock(RagService.class);
    private final SecurityContext securityContext = mock(SecurityContext.class);
    private final UUID tenantId = UUID.randomUUID();
    private final Authentication authentication = mock(Authentication.class);
    private final KnowledgeController controller = new KnowledgeController(
            repository, ragService, securityContext, new PiiOutputScanner(new PiiDetector()));

    @Test
    void masksPiiBeforeSavingAndIndexingMarkdownAndStoresBasename() throws Exception {
        when(securityContext.tenantId(authentication)).thenReturn(tenantId);
        when(repository.save(any(KnowledgeDoc.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        MockMultipartFile file = new MockMultipartFile(
                "file", "C:\\private\\refund-faq.md", "text/markdown",
                "Contact jane@example.com for refund help."
                        .getBytes(StandardCharsets.UTF_8));

        controller.upload(authentication, "FAQ for jane@example.com", file);

        ArgumentCaptor<KnowledgeDoc> docCaptor = ArgumentCaptor.forClass(KnowledgeDoc.class);
        verify(repository, org.mockito.Mockito.times(2)).save(docCaptor.capture());
        KnowledgeDoc saved = docCaptor.getAllValues().getFirst();
        assertThat(saved.title()).doesNotContain("jane@example.com");
        assertThat(saved.content()).doesNotContain("jane@example.com");
        assertThat(saved.indexed()).isTrue();
        verify(ragService).ingestFaq(
                tenantId, saved.id(), saved.title(), "MARKDOWN", saved.content());
    }

    @Test
    void rejectsUnsupportedFilesBeforePersisting() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "secret".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> controller.upload(authentication, "Notes", file))
                .isInstanceOf(TriageException.class);

        org.mockito.Mockito.verifyNoInteractions(repository, ragService);
    }

    @Test
    void rejectsPdfExtensionWhenFileSignatureIsNotPdf() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "faq.pdf", "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> controller.upload(authentication, "FAQ", file))
                .isInstanceOf(TriageException.class);

        org.mockito.Mockito.verifyNoInteractions(repository, ragService);
    }

    @Test
    void extractsAndIndexesValidPdfForTenant() throws Exception {
        when(securityContext.tenantId(authentication)).thenReturn(tenantId);
        when(repository.save(any(KnowledgeDoc.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(ragService.extractPdfText(any(byte[].class)))
                .thenReturn("Refunds are available within 30 days.");
        MockMultipartFile file = new MockMultipartFile(
                "file", "refund-policy.pdf", "application/pdf",
                "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));

        KnowledgeController.KnowledgeResponse response =
                controller.upload(authentication, "Refund policy", file);

        assertThat(response.sourceType()).isEqualTo("PDF");
        ArgumentCaptor<KnowledgeDoc> docCaptor = ArgumentCaptor.forClass(KnowledgeDoc.class);
        verify(repository, org.mockito.Mockito.times(2)).save(docCaptor.capture());
        KnowledgeDoc saved = docCaptor.getAllValues().getFirst();
        assertThat(saved.content()).isEqualTo("Refunds are available within 30 days.");
        assertThat(saved.indexed()).isTrue();
        verify(ragService).ingestFaq(
                tenantId, saved.id(), "Refund policy", "PDF", saved.content());
    }
}
