package io.github.maximeclaisse.rag.web;

import io.github.maximeclaisse.rag.ask.AskStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Bridges {@link AskStream} onto an SSE response. */
final class SseEmitterAskStream implements AskStream {

    private final SseEmitter emitter;

    SseEmitterAskStream(SseEmitter emitter) {
        this.emitter = emitter;
    }

    @Override
    public void token(String text) {
        send("token", Map.of("text", text));
    }

    @Override
    public void sources(List<Source> sources) {
        send("sources", sources);
    }

    @Override
    public void error(String message) {
        send("error", Map.of("message", message));
    }

    @Override
    public void done() {
        send("done", Map.of());
        emitter.complete();
    }

    private void send(String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            // The client went away: nothing left to do, the subscription is cancelled by the
            // controller's completion callback.
        }
    }
}
