package io.github.maximeclaisse.rag.llm;

import java.util.Locale;

/**
 * Turns provider exceptions into messages a user can act on. The raw payload is kept for other
 * failures; the three usual configuration mistakes get an explicit instruction instead.
 */
public final class ProviderFailure {

    private ProviderFailure() {}

    public static String describe(Throwable throwable) {
        String chain = chainText(throwable);
        if (chain.contains("401") || chain.contains("unauthorized")) {
            return "The provider rejected the credentials (401). Set LLM_API_KEY "
                    + "(copy .env.example to .env) and retry.";
        }
        if (chain.contains("402")
                || chain.contains("payment")
                || chain.contains("billing")
                || chain.contains("budget")) {
            return "The provider refused the request for billing reasons (402). Add a payment method "
                    + "or a budget to the provider account, then retry.";
        }
        if (chain.contains("429") || chain.contains("rate limit")) {
            return "The provider rate-limited the request (429). Wait a moment and retry.";
        }
        return rootMessage(throwable);
    }

    private static String chainText(Throwable throwable) {
        StringBuilder text = new StringBuilder();
        Throwable current = throwable;
        while (current != null) {
            text.append(current.getClass().getSimpleName())
                    .append(' ')
                    .append(current.getMessage())
                    .append(' ');
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return text.toString().toLowerCase(Locale.ROOT);
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null ? current.getClass().getSimpleName() : message;
    }
}
