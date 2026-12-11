package com.triageiq.pii;

import com.triageiq.ticket.DraftReply;
import com.triageiq.ticket.DraftReplyRepository;
import com.triageiq.ticket.Ticket;
import com.triageiq.ticket.TicketAiResult;
import com.triageiq.ticket.TicketAiResultRepository;
import com.triageiq.ticket.TicketRepository;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class LegacySensitiveDataMigrator implements ApplicationRunner {
    private static final int BATCH_SIZE = 100;

    private final TicketRepository ticketRepository;
    private final DraftReplyRepository draftReplyRepository;
    private final TicketAiResultRepository ticketAiResultRepository;
    private final AesGcmEncryptor encryptor;
    private final PiiOutputScanner outputScanner;

    public LegacySensitiveDataMigrator(
            TicketRepository ticketRepository,
            DraftReplyRepository draftReplyRepository,
            TicketAiResultRepository ticketAiResultRepository,
            AesGcmEncryptor encryptor,
            PiiOutputScanner outputScanner) {
        this.ticketRepository = ticketRepository;
        this.draftReplyRepository = draftReplyRepository;
        this.ticketAiResultRepository = ticketAiResultRepository;
        this.encryptor = encryptor;
        this.outputScanner = outputScanner;
    }

    @Override
    public void run(ApplicationArguments args) {
        migrateTicketSubjects();
        migrateCustomerReferences();
        migrateApprovedDrafts();
        migrateAiOutputs();
    }

    private void migrateTicketSubjects() {
        List<Ticket> batch;
        do {
            batch = ticketRepository.findAllBySubjectOriginalIsNull(
                    PageRequest.of(0, BATCH_SIZE));
            for (Ticket ticket : batch) {
                String originalSubject = ticket.subject();
                ticket.migrateLegacySubject(
                        outputScanner.scanAndRedact(originalSubject),
                        encryptor.encrypt(originalSubject));
            }
            if (!batch.isEmpty()) {
                ticketRepository.saveAll(batch);
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private void migrateApprovedDrafts() {
        List<DraftReply> batch;
        do {
            batch = draftReplyRepository
                    .findAllByApprovedDraftEncryptedIsNullAndApprovedDraftIsNotNull(
                            PageRequest.of(0, BATCH_SIZE));
            for (DraftReply draft : batch) {
                draft.migrateLegacyApprovedDraft(
                        encryptor.encrypt(draft.legacyApprovedDraft()));
            }
            if (!batch.isEmpty()) {
                draftReplyRepository.saveAll(batch);
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private void migrateCustomerReferences() {
        List<Ticket> batch;
        do {
            batch = ticketRepository.findAllByCustomerRefOriginalIsNullAndCustomerRefIsNotNull(
                    PageRequest.of(0, BATCH_SIZE));
            for (Ticket ticket : batch) {
                String originalCustomerRef = ticket.customerRef();
                ticket.migrateLegacyCustomerRef(
                        outputScanner.scanAndRedact(originalCustomerRef),
                        encryptor.encrypt(originalCustomerRef));
            }
            if (!batch.isEmpty()) {
                ticketRepository.saveAll(batch);
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private void migrateAiOutputs() {
        List<TicketAiResult> batch;
        do {
            batch = ticketAiResultRepository.findAllByPiiScrubbedFalse(
                    PageRequest.of(0, BATCH_SIZE));
            for (TicketAiResult result : batch) {
                result.scrubPii(
                        outputScanner.scanAndRedact(result.rawOutput()),
                        outputScanner.scanAndRedact(result.reasoning()));
            }
            if (!batch.isEmpty()) {
                ticketAiResultRepository.saveAll(batch);
            }
        } while (batch.size() == BATCH_SIZE);
    }
}
