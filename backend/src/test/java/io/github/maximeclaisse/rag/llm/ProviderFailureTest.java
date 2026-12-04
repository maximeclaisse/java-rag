package io.github.maximeclaisse.rag.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProviderFailureTest {

    @Test
    void explainsAMissingApiKey() {
        assertThat(ProviderFailure.describe(
                        new RuntimeException("401: {\"detail\":\"Missing or unsupported credentials\"}")))
                .contains("LLM_API_KEY");
    }

    @Test
    void explainsABillingRefusal() {
        assertThat(
                        ProviderFailure.describe(
                                new RuntimeException(
                                        "402: {\"message\":\"You need a subscription to access this API.\",\"type\":\"billing_no_api_budget_configured\"}")))
                .contains("billing")
                .contains("payment method");
    }

    @Test
    void explainsRateLimiting() {
        assertThat(ProviderFailure.describe(new RuntimeException("429: rate limit exceeded")))
                .contains("rate-limited");
    }

    @Test
    void keepsTheRootCauseForOtherFailures() {
        RuntimeException failure = new RuntimeException("wrapper", new IllegalStateException("disk full"));
        assertThat(ProviderFailure.describe(failure)).isEqualTo("disk full");
    }
}
