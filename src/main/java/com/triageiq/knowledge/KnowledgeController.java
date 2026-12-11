package com.triageiq.knowledge;

import com.triageiq.security.SecurityContext;
import com.triageiq.common.TriageException;
import com.triageiq.pii.PiiOutputScanner;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import com.triageiq.ai.rag.RagService;

@RestController
@RequestMapping("/api/knowledge")
@Validated
public class KnowledgeController {
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_TEXT_CHARS = 1_000_000;

    private final KnowledgeDocRepository repository;
    private final RagService ragService;
    private final SecurityContext securityContext;
    private final PiiOutputScanner outputScanner;

    public KnowledgeController(KnowledgeDocRepository repository,
                               RagService ragService,
                               SecurityContext securityContext,
                               PiiOutputScanner outputScanner) {
        this.repository = repository;
        this.ragService = ragService;
        this.securityContext = securityContext;
        this.outputScanner = outputScanner;
    }

    @PostMapping(value = "/docs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public KnowledgeResponse upload(
            Authentication authentication,
            @RequestParam @NotBlank @Size(max = 255) String title,
            @RequestPart("file") MultipartFile file) throws java.io.IOException {
        if (file.isEmpty() || file.getSize() > MAX_FILE_BYTES) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "File must be between 1 byte and 10 MB",
                    "/problems/invalid-knowledge-file-size");
        }
        UUID tenantId = securityContext.tenantId(authentication);
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank()) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "A filename is required",
                    "/problems/invalid-knowledge-file");
        }
        filename = safeFilename(filename);
        String normalizedFilename = filename.toLowerCase(Locale.ROOT);
        String content;
        String sourceType;
        byte[] fileBytes = file.getBytes();
        if (normalizedFilename.endsWith(".pdf")) {
            if (fileBytes.length < 5
                    || !new String(fileBytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
                throw new TriageException(
                        HttpStatus.BAD_REQUEST, "Uploaded file is not a valid PDF",
                        "/problems/invalid-knowledge-file");
            }
            try {
                content = ragService.extractPdfText(fileBytes);
            } catch (IllegalArgumentException exception) {
                throw new TriageException(
                        HttpStatus.BAD_REQUEST, "Unable to read uploaded PDF",
                        "/problems/invalid-knowledge-file");
            }
            sourceType = "PDF";
        } else if (normalizedFilename.endsWith(".md")) {
            try {
                content = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(fileBytes))
                        .toString();
            } catch (CharacterCodingException exception) {
                throw new TriageException(
                        HttpStatus.BAD_REQUEST, "Markdown file must contain valid UTF-8 text",
                        "/problems/invalid-knowledge-file");
            }
            sourceType = "MARKDOWN";
        } else {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST, "Only PDF and Markdown uploads are supported",
                    "/problems/unsupported-knowledge-file");
        }
        if (content.isBlank() || content.length() > MAX_TEXT_CHARS) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST,
                    "Extracted document text must be non-empty and no larger than 1 million characters",
                    "/problems/invalid-knowledge-content");
        }
        String safeTitle = outputScanner.scanAndRedact(title.trim());
        if (safeTitle.length() > 255) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST,
                    "Title must be no more than 255 characters after PII masking",
                    "/problems/invalid-knowledge-title");
        }
        filename = outputScanner.scanAndRedact(filename);
        content = outputScanner.scanAndRedact(content);
        KnowledgeDoc saved = repository.save(
                new KnowledgeDoc(tenantId, safeTitle, sourceType, filename, content));
        ragService.ingestFaq(
                tenantId, saved.id(), safeTitle, sourceType, content);
        saved.markIndexed();
        repository.save(saved);
        return new KnowledgeResponse(saved.id(), safeTitle, sourceType);
    }

    private String safeFilename(String filename) {
        String normalized = filename.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    public record KnowledgeResponse(UUID id, String title, String sourceType) {}
}
