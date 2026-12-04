package io.github.maximeclaisse.rag.web;

import io.github.maximeclaisse.rag.ask.AskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Ask")
@RestController
@RequestMapping("/api/projects/{projectId}")
public class AskController {

    /** Long enough for a slow local model to finish a paragraph. */
    private static final long STREAM_TIMEOUT_MS = 180_000;

    public record AskRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotBlank @Size(max = 2000)
            String question) {}

    private final AskService askService;

    public AskController(AskService askService) {
        this.askService = askService;
    }

    /**
     * Answers from the project's documents, streamed as SSE: {@code token} events while the answer
     * is generated, then one {@code sources} event, then {@code done}.
     */
    @Operation(operationId = "askProject", summary = "Ask a question about a project's documents (SSE)")
    @ApiResponse(
            responseCode = "200",
            description = "text/event-stream: token, sources and done events",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE))
    @PostMapping(
            value = "/ask",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(@PathVariable UUID projectId, @Valid @RequestBody AskRequest request) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        // Throws ProjectNotFoundException before anything is written, so a missing project is a
        // plain 404 rather than an empty stream.
        Runnable cancel = askService.ask(projectId, request.question(), new SseEmitterAskStream(emitter));

        emitter.onCompletion(cancel);
        emitter.onTimeout(cancel);
        emitter.onError(error -> cancel.run());
        return emitter;
    }
}
