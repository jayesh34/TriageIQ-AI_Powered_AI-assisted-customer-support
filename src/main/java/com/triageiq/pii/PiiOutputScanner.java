package com.triageiq.pii;

import org.springframework.stereotype.Component;

@Component
public class PiiOutputScanner {
    private final PiiDetector detector;

    public PiiOutputScanner(PiiDetector detector) {
        this.detector = detector;
    }

    public String scanAndRedact(String output) {
        if (output == null || output.isBlank()) {
            return output;
        }
        StringBuilder redacted = new StringBuilder(output);
        var matches = detector.detect(output);
        for (int i = matches.size() - 1; i >= 0; i--) {
            PiiMatch match = matches.get(i);
            redacted.replace(match.start(), match.end(),
                    "<" + match.type().name() + "_REDACTED>");
        }
        return redacted.toString();
    }

    public boolean containsPii(String output) {
        return output != null && !detector.detect(output).isEmpty();
    }
}
