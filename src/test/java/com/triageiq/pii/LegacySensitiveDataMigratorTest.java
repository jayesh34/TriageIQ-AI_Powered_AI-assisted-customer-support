package com.triageiq.pii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triageiq.ticket.DraftReply;
import com.triageiq.ticket.DraftReplyRepository;
import com.triageiq.ticket.Ticket;
import com.triageiq.ticket.TicketAiResult;
import com.triageiq.ticket.TicketAiResultRepository;
import com.triageiq.ticket.TicketRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

class LegacySensitiveDataMigratorTest {
    private final TicketRepository tickets = mock(TicketRepository.class);
    private final DraftReplyRepository drafts = mock(DraftReplyRepository.class);
    private final TicketAiResultRepository aiResults = mock(TicketAiResultRepository.class);
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor(
            new PiiEncryptionProperties("0123456789abcdef0123456789abcdef"));
    private final LegacySensitiveDataMigrator migrator = new LegacySensitiveDataMigrator(
            tickets, drafts, aiResults, encryptor, new PiiOutputScanner(new PiiDetector()));

    @Test
    void migratesLegacySubjectsAndApprovedDraftsInEncryptedBatches() {
        String rawSubject = "Contact jane@example.com";
        Ticket ticket = new Ticket(
                UUID.randomUUID(), UUID.randomUUID(), "jane@example.com",
                null, null, null, rawSubject, null, new byte[12], "masked body");
        DraftReply draft = mock(DraftReply.class);
        when(draft.legacyApprovedDraft()).thenReturn("Reply to jane@example.com");
        when(tickets.findAllBySubjectOriginalIsNull(any(Pageable.class)))
                .thenReturn(List.of(ticket), List.of());
        when(tickets.findAllByCustomerRefOriginalIsNullAndCustomerRefIsNotNull(
                any(Pageable.class)))
                .thenReturn(List.of(ticket), List.of());
        when(drafts.findAllByApprovedDraftEncryptedIsNullAndApprovedDraftIsNotNull(
                any(Pageable.class)))
                .thenReturn(List.of(draft), List.of());
        TicketAiResult aiResult = new TicketAiResult(
                UUID.randomUUID(), UUID.randomUUID(), "test/model", "masked",
                "Output to jane@example.com", 0.9, 10, null, null,
                "Customer jane@example.com requested help");
        aiResult.scrubPii("Output to jane@example.com", "Customer jane@example.com requested help");
        when(aiResults.findAllByPiiScrubbedFalse(any(Pageable.class)))
                .thenReturn(List.of(aiResult), List.of());

        migrator.run(null);

        assertThat(ticket.subject()).doesNotContain("jane@example.com")
                .contains("<EMAIL_REDACTED>");
        assertThat(encryptor.decrypt(ticket.subjectOriginal())).isEqualTo(rawSubject);
        assertThat(ticket.customerRef()).doesNotContain("jane@example.com");
        assertThat(encryptor.decrypt(ticket.customerRefOriginal()))
                .isEqualTo("jane@example.com");
        ArgumentCaptor<byte[]> encryptedDraft = ArgumentCaptor.forClass(byte[].class);
        verify(draft).migrateLegacyApprovedDraft(encryptedDraft.capture());
        assertThat(encryptor.decrypt(encryptedDraft.getValue()))
                .isEqualTo("Reply to jane@example.com");
        verify(tickets, org.mockito.Mockito.times(2)).saveAll(List.of(ticket));
        verify(drafts).saveAll(List.of(draft));
        verify(aiResults).saveAll(List.of(aiResult));
        assertThat(aiResult.rawOutput()).doesNotContain("jane@example.com");
        assertThat(aiResult.reasoning()).doesNotContain("jane@example.com");
    }
}
