package io.github.maximeclaisse.rag.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Logs, once at startup, which providers the application talks to and whether it has credentials.
 * A missing key otherwise only shows up as a provider 401 on the first upload, far from its cause.
 *
 */
@Component
public class LlmDiagnostics {

    private static final Logger log = LoggerFactory.getLogger(LlmDiagnostics.class);

    public LlmDiagnostics(
            @Value("${spring.ai.openai.base-url}") String baseUrl,
            @Value("${spring.ai.openai.chat.model}") String chatModel,
            @Value("${spring.ai.openai.embedding.model}") String embeddingModel,
            @Value("${spring.ai.openai.api-key:}") String apiKey) {
        log.info("LLM: base-url={} chat={} embeddings={} api-key={}", baseUrl, chatModel, embeddingModel, mask(apiKey));
        if (isBlank(apiKey)) {
            log.warn("LLM_API_KEY is not set: document ingestion will fail at the EMBEDDING stage. "
                    + "Copy .env.example to .env and set the key (or export LLM_API_KEY).");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Never log the key itself: the last four characters are enough to tell keys apart. */
    static String mask(String apiKey) {
        if (isBlank(apiKey)) {
            return "MISSING";
        }
        if (apiKey.length() <= 8) {
            return "configured (****)";
        }
        return "configured (****" + apiKey.substring(apiKey.length() - 4) + ")";
    }
}
