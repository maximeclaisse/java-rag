package io.github.maximeclaisse.rag.ask;

import io.github.maximeclaisse.rag.llm.ProviderFailure;
import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import io.github.maximeclaisse.rag.project.ProjectRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

/**
 * Answers a question from one project's corpus.
 *
 * <p>Retrieval is filtered on {@code projectId}: a project never sees another one's chunks. The
 * answer is streamed token by token, then the sources it was grounded on are sent.
 */
@Service
public class AskService {

    static final int TOP_K = 5;
    static final int EXCERPT_LENGTH = 240;
    static final String NOT_FOUND = "Je ne trouve pas cette information dans les documents de ce projet.";

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    private static final String SYSTEM_PROMPT = """
            You answer questions using only the provided CONTEXT.
            Rules:
            - If the context does not contain the answer, say so clearly; never invent.
            - Cite sources as [1], [2]... at the end of the relevant sentences, referring to the
              numbers in the context.
            - Answer in the language of the question, concisely.
            """;

    private final VectorStore vectorStore;
    private final ChatModel chatModel;
    private final ProjectRepository projects;

    public AskService(VectorStore vectorStore, ChatModel chatModel, ProjectRepository projects) {
        this.vectorStore = vectorStore;
        this.chatModel = chatModel;
        this.projects = projects;
    }

    /**
     * Starts answering. Returns a cancellation handle so the caller can stop the model call when the
     * client disconnects. Throws {@link ProjectNotFoundException} synchronously, before any event.
     */
    public Runnable ask(UUID projectId, String question, AskStream stream) {
        if (!projects.existsById(projectId)) {
            throw new ProjectNotFoundException(projectId);
        }

        List<Document> chunks = retrieve(projectId, question);
        if (chunks.isEmpty()) {
            stream.token(NOT_FOUND);
            stream.sources(List.of());
            stream.done();
            return () -> {};
        }

        Prompt prompt = buildPrompt(chunks, question);
        Flux<ChatResponse> responses = chatModel.stream(prompt);

        Disposable subscription = responses.subscribe(
                response -> {
                    String text = textOf(response);
                    if (text != null && !text.isEmpty()) {
                        stream.token(text);
                    }
                },
                error -> {
                    log.error("Answering failed for project {}", projectId, error);
                    stream.error(ProviderFailure.describe(error));
                    stream.done();
                },
                () -> {
                    stream.sources(sources(chunks));
                    stream.done();
                });

        return subscription::dispose;
    }

    private List<Document> retrieve(UUID projectId, String question) {
        SearchRequest request = SearchRequest.builder()
                .query(question)
                .topK(TOP_K)
                .filterExpression("projectId == '" + projectId + "'")
                .build();
        List<Document> results = vectorStore.similaritySearch(request);
        return results == null ? List.of() : results;
    }

    static Prompt buildPrompt(List<Document> chunks, String question) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            context.append('[').append(i + 1).append("] ");
            String filename = string(chunk.getMetadata().get("filename"));
            if (filename != null) {
                context.append("(").append(filename);
                Integer page = integer(chunk.getMetadata().get("page_number"));
                if (page != null) {
                    context.append(", page ").append(page);
                }
                context.append(")\n");
            }
            context.append(chunk.getText()).append("\n\n");
        }

        String user = "CONTEXTE:\n" + context + "\nQUESTION: " + question;
        return new Prompt(List.of(new SystemMessage(SYSTEM_PROMPT), new UserMessage(user)));
    }

    static List<AskStream.Source> sources(List<Document> chunks) {
        List<AskStream.Source> sources = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            Map<String, Object> metadata = chunk.getMetadata();
            sources.add(new AskStream.Source(
                    i + 1,
                    string(metadata.get("documentId")),
                    string(metadata.get("filename")),
                    integer(metadata.get("page_number")),
                    integer(metadata.get("chunkIndex")),
                    score(metadata.get("distance")),
                    excerpt(chunk.getText())));
        }
        return sources;
    }

    private static String textOf(ChatResponse response) {
        if (response == null
                || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    /** pgvector returns the cosine distance; the UI shows a similarity. */
    private static Double score(Object distance) {
        if (distance instanceof Number number) {
            return 1 - number.doubleValue();
        }
        return null;
    }

    private static String excerpt(String text) {
        if (text == null) {
            return "";
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        return normalized.length() <= EXCERPT_LENGTH ? normalized : normalized.substring(0, EXCERPT_LENGTH) + "…";
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static Integer integer(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
