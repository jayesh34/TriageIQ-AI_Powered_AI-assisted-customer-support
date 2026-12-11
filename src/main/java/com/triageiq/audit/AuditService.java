package com.triageiq.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void record(UUID tenantId, UUID actorId, UUID ticketId,
                       String action, Map<String, Object> details) {
        try {
            String json = objectMapper.writeValueAsString(details);
            repository.save(new AuditLog(tenantId, actorId, ticketId, action, json));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize audit details", exception);
        }
    }
}
