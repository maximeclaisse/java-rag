package io.github.maximeclaisse.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IngestionFailureTest {

    @Test
    void explainsAMissingApiKey() {
        assertThat(IngestionFailure.describe(
                        new RuntimeException("401: {\"detail\":\"Missing or unsupported credentials\"}")))
                .contains("LLM_API_KEY");
    }

    @Test
    void explainsABillingRefusal() {
        assertThat(
                        IngestionFailure.describe(
                                new RuntimeException(
                                        "402: {\"message\":\"You need a subscription to access this API.\",\"type\":\"billing_no_api_budget_configured\"}")))
                .contains("billing")
                .contains("payment method");
    }

    @Test
    void explainsRateLimiting() {
        assertThat(IngestionFailure.describe(new RuntimeException("429: rate limit exceeded")))
                .contains("rate-limited");
    }

    @Test
    void keepsTheRootCauseForOtherFailures() {
        RuntimeException failure = new RuntimeException("wrapper", new IllegalStateException("disk full"));
        assertThat(IngestionFailure.describe(failure)).isEqualTo("disk full");
    }
}
