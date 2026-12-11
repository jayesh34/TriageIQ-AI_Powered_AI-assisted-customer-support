package com.triageiq.integration;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.triageiq.common.TriageException;
import com.triageiq.ticket.TicketDto;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketIntakeWebhookController {
    private static final int MAX_PAYLOAD_BYTES = 64 * 1024;
    private final WebhookIntegrationService integrationService;
    private final WebhookIntakeService intakeService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public TicketIntakeWebhookController(WebhookIntegrationService integrationService,
                                         WebhookIntakeService intakeService,
                                         ObjectMapper objectMapper, Validator validator) {
        this.integrationService = integrationService;
        this.intakeService = intakeService;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    @PostMapping(path = "/api/integrations/{workspaceSlug}/email",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public IntakeResponse email(@PathVariable String workspaceSlug,
                                @RequestHeader("X-TriageIQ-Timestamp") String timestamp,
                                @RequestHeader("X-TriageIQ-Event-Id") String eventId,
                                @RequestHeader("X-TriageIQ-Signature") String signature,
                                @RequestBody byte[] body) {
        requirePayloadSize(body);
        WebhookIntegrationService.VerifiedIntegration integration =
                integrationService.verify(workspaceSlug,
                        WebhookIntegrationService.Source.EMAIL,
                        timestamp, eventId, signature, body);
        EmailMessageRequest payload = parse(body, EmailMessageRequest.class);
        validate(payload);
        var result = intakeService.ingest(integration, payload.messageId(),
                new TicketDto.CreateRequest(payload.subject(), payload.text(),
                        payload.customerRef(), payload.from()));
        return new IntakeResponse(
                result.ticketId(), result.duplicate(), result.status().name());
    }

    @PostMapping(path = "/api/integrations/{workspaceSlug}/crm",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public IntakeResponse crm(@PathVariable String workspaceSlug,
                              @RequestHeader("X-TriageIQ-Timestamp") String timestamp,
                              @RequestHeader("X-TriageIQ-Event-Id") String eventId,
                              @RequestHeader("X-TriageIQ-Signature") String signature,
                              @RequestBody byte[] body) {
        requirePayloadSize(body);
        WebhookIntegrationService.VerifiedIntegration integration =
                integrationService.verify(workspaceSlug,
                        WebhookIntegrationService.Source.CRM,
                        timestamp, eventId, signature, body);
        CrmTicketRequest payload = parse(body, CrmTicketRequest.class);
        validate(payload);
        var result = intakeService.ingest(integration, payload.externalTicketId(),
                new TicketDto.CreateRequest(payload.subject(), payload.description(),
                        payload.customerRef(), payload.customerEmail()));
        return new IntakeResponse(
                result.ticketId(), result.duplicate(), result.status().name());
    }

    private <T> T parse(byte[] body, Class<T> type) {
        try {
            return objectMapper.readValue(body, type);
        } catch (IOException exception) {
            throw invalidPayload();
        }
    }

    private void requirePayloadSize(byte[] body) {
        if (body.length == 0 || body.length > MAX_PAYLOAD_BYTES) {
            throw invalidPayload();
        }
    }

    private <T> void validate(T payload) {
        Set<ConstraintViolation<T>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            throw invalidPayload();
        }
    }

    private TriageException invalidPayload() {
        return new TriageException(
                HttpStatus.BAD_REQUEST, "Webhook payload is invalid",
                "/problems/invalid-webhook-payload");
    }

    public record EmailMessageRequest(
            @NotBlank @Size(max = 255) String messageId,
            @Email @NotBlank @Size(max = 255) String from,
            @NotBlank @Size(max = 255) String subject,
            @NotBlank @Size(max = 20_000) String text,
            @Size(max = 255) String customerRef) {}

    public record CrmTicketRequest(
            @NotBlank @Size(max = 255) String externalTicketId,
            @Email @NotBlank @Size(max = 255) String customerEmail,
            @Size(max = 255) String customerRef,
            @NotBlank @Size(max = 255) String subject,
            @NotBlank @Size(max = 20_000) String description) {}

    public record IntakeResponse(UUID ticketId, boolean duplicate, String status) {}
}
