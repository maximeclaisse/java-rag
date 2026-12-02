package io.github.maximeclaisse.rag.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Smallest possible end-to-end check: the browser calls {@code GET /api/status} through the
 * generated TypeScript client, and this controller answers.
 *
 * <p>Every HTTP endpoint lives under {@code /api}, the only path the Vite dev server and nginx
 * proxy to the backend, and in this package so that springdoc only documents our own API.
 */
@Tag(name = "Status")
@RestController
@RequestMapping("/api")
public class StatusController {

    public record StatusResponse(String status) {}

    @Operation(operationId = "getStatus", summary = "Reports that the backend is up")
    @GetMapping(value = "/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public StatusResponse status() {
        return new StatusResponse("ok");
    }
}
