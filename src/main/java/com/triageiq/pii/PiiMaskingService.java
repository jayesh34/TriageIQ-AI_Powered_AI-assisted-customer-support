package com.triageiq.pii;

import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PiiMaskingService {
    private static final Pattern TOKEN = Pattern.compile("<(AADHAAR|PAN|PHONE|EMAIL|CARD)_([0-9]+)>");

    private final PiiDetector detector;
    private final AesGcmEncryptor encryptor;
    private final PiiTokenVaultRepository repository;
    private final long ttlHours;

    public PiiMaskingService(PiiDetector detector, AesGcmEncryptor encryptor,
                             PiiTokenVaultRepository repository,
                             @Value("${triageiq.pii.ttl-hours:24}") long ttlHours) {
        this.detector = detector;
        this.encryptor = encryptor;
        this.repository = repository;
        this.ttlHours = ttlHours;
    }

    @Transactional
    public PiiMaskingResult mask(UUID tenantId, UUID ticketId, String text) {
        if (text == null || text.isEmpty()) {
            return new PiiMaskingResult(text == null ? "" : text, new EnumMap<>(PiiType.class));
        }
        List<PiiMatch> matches = detector.detect(text);
        if (matches.isEmpty()) {
            return new PiiMaskingResult(text, new EnumMap<>(PiiType.class));
        }

        Map<PiiType, Integer> counts = new EnumMap<>(PiiType.class);
        Map<String, String> rawToToken = new HashMap<>();
        StringBuilder masked = new StringBuilder(text);
        for (int i = matches.size() - 1; i >= 0; i--) {
            PiiMatch match = matches.get(i);
            String key = match.type().name() + ":" + match.value();
            String token = rawToToken.get(key);
            if (token == null) {
                int next = counts.getOrDefault(match.type(), 0) + 1;
                counts.put(match.type(), next);
                token = "<" + match.type().name() + "_" + next + ">";
                rawToToken.put(key, token);
                PiiTokenVault vaultEntry = new PiiTokenVault(
                        tenantId,
                        ticketId,
                        token,
                        encryptor.encrypt(match.value()),
                        match.type(),
                        Instant.now().plusSeconds(ttlHours * 3600));
                repository.save(vaultEntry);
            }
            masked.replace(match.start(), match.end(), token);
        }
        return new PiiMaskingResult(masked.toString(), counts);
    }

    @Transactional(readOnly = true)
    public String unmask(UUID tenantId, UUID ticketId, String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        Matcher matcher = TOKEN.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String token = matcher.group();
            String replacement = repository
                    .findByTenantIdAndTicketIdAndTokenAndExpiresAtAfter(
                            tenantId, ticketId, token, Instant.now())
                    .map(entry -> encryptor.decrypt(entry.encryptedValue()))
                    .orElse(token);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
