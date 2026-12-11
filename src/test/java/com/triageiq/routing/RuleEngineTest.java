package com.triageiq.routing;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageiq.pipeline.Sentiment;
import com.triageiq.pipeline.TriageResult;
import com.triageiq.ticket.Category;
import com.triageiq.ticket.Priority;
import org.junit.jupiter.api.Test;

class RuleEngineTest {
    private final RuleEngine engine = new RuleEngine();

    @Test
    void angryPaymentBecomesP0() {
        var result = new TriageResult(
                Sentiment.ANGRY, 5, Category.PAYMENT, false, 0.9, "Payment complaint");
        assertThat(engine.evaluate(result, "payment failed").priority()).isEqualTo(Priority.P0);
    }

    @Test
    void highUrgencySecurityBecomesP1() {
        var result = new TriageResult(
                Sentiment.NEGATIVE, 8, Category.SECURITY, false, 0.8, "Suspicious login");
        assertThat(engine.evaluate(result, "account hacked").priority()).isEqualTo(Priority.P1);
    }

    @Test
    void lowConfidenceRoutesToManualQueue() {
        var result = new TriageResult(
                Sentiment.NEUTRAL, 3, Category.GENERAL, true, 0.59, "Uncertain");
        var decision = engine.evaluate(result, "help");
        assertThat(decision.manualQueue()).isTrue();
        assertThat(decision.priority()).isEqualTo(Priority.P2);
    }

    @Test
    void neutralRefundStatusBecomesP3() {
        var result = new TriageResult(
                Sentiment.NEUTRAL, 2, Category.REFUND, true, 0.95, "Status query");
        var decision = engine.evaluate(result, "What is the status of my refund?");
        assertThat(decision.priority()).isEqualTo(Priority.P3);
        assertThat(decision.manualQueue()).isTrue();
    }

    @Test
    void liveProductStatusRequestsAreAlwaysHeldForAnAgent() {
        var result = new TriageResult(
                Sentiment.NEUTRAL, 2, Category.GENERAL, true, 0.95, "Status query");

        assertThat(engine.evaluate(result, "Where is my order?").manualQueue()).isTrue();
        assertThat(engine.evaluate(result, "Order status please").manualQueue()).isTrue();
        assertThat(engine.evaluate(result, "Mera order kahan hai").manualQueue()).isTrue();
    }
}
