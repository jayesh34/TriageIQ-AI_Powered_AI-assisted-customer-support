package com.triageiq.routing;

import com.triageiq.pipeline.TriageResult;
import com.triageiq.ticket.Category;
import com.triageiq.ticket.Priority;
import com.triageiq.pipeline.Sentiment;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class RuleEngine {
    private static final Pattern LIVE_STATUS_INQUIRY = Pattern.compile(
            "(?is).*\\b(?:status|track(?:ing)?|shipment|delivery\\s+status|"
                    + "order\\s+update|refund\\s+(?:progress|status)|product\\s+status)\\b.*"
                    + "|.*\\bwhere\\s+is\\s+my\\s+(?:order|package|product)\\b.*"
                    + "|.*\\b(?:mera\\s+(?:order|package)|order)\\s+kah[ae]n\\b.*");

    public RuleDecision evaluate(TriageResult triage, String maskedText) {
        if (maskedText != null && LIVE_STATUS_INQUIRY.matcher(maskedText).matches()) {
            Priority priority = triage.urgencyScore() >= 9 ? Priority.P0
                    : triage.urgencyScore() >= 7 ? Priority.P1
                    : triage.urgencyScore() >= 4 ? Priority.P2 : Priority.P3;
            return new RuleDecision(priority, true);
        }
        if (triage.confidence() < 0.6) {
            return new RuleDecision(Priority.P2, true);
        }
        if (triage.sentiment() == Sentiment.ANGRY
                && triage.category() == Category.PAYMENT) {
            return new RuleDecision(Priority.P0, false);
        }
        if ((triage.category() == Category.PAYMENT
                || triage.category() == Category.SECURITY)
                && triage.urgencyScore() >= 8) {
            return new RuleDecision(triage.category() == Category.PAYMENT
                    ? Priority.P0 : Priority.P1, false);
        }
        boolean refundStatusQuery = triage.category() == Category.REFUND
                && maskedText != null
                && maskedText.toLowerCase().matches("(?s).*\\b(status|track|where|refund)\\b.*");
        if (refundStatusQuery && triage.sentiment() == Sentiment.NEUTRAL) {
            return new RuleDecision(Priority.P3, false);
        }
        if (triage.urgencyScore() >= 9) {
            return new RuleDecision(Priority.P0, false);
        }
        if (triage.urgencyScore() >= 7) {
            return new RuleDecision(Priority.P1, false);
        }
        if (triage.urgencyScore() >= 4) {
            return new RuleDecision(Priority.P2, false);
        }
        return new RuleDecision(Priority.P3, false);
    }

    public record RuleDecision(Priority priority, boolean manualQueue) {}
}
