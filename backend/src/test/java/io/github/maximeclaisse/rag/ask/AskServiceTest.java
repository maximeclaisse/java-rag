package io.github.maximeclaisse.rag.ask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import io.github.maximeclaisse.rag.project.ProjectRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import reactor.core.publisher.Flux;

@ExtendWith(MockitoExtension.class)
class AskServiceTest {

    private static final UUID PROJECT_ID = UUID.randomUUID();

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ChatModel chatModel;

    @Mock
    private ProjectRepository projects;

    @InjectMocks
    private AskService askService;

    @Test
    void streamsTheAnswerThenItsSources() {
        givenProject();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk()));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(response("Bonjour "), response("monde")));

        RecordingStream stream = new RecordingStream();
        askService.ask(PROJECT_ID, "Qu'est-ce que le chunking ?", stream);

        assertThat(stream.tokens).containsExactly("Bonjour ", "monde");
        assertThat(stream.sources).singleElement().satisfies(source -> {
            assertThat(source.index()).isEqualTo(1);
            assertThat(source.filename()).isEqualTo("cours.pdf");
            assertThat(source.page()).isEqualTo(12);
            assertThat(source.chunkIndex()).isEqualTo(3);
            assertThat(source.score()).isEqualTo(0.8);
            assertThat(source.excerpt()).startsWith("Le chunking");
        });
        assertThat(stream.done).isTrue();
        assertThat(stream.error).isNull();
    }

    @Test
    void sendsTheRetrievedChunksToTheModel() {
        givenProject();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk()));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.empty());

        askService.ask(PROJECT_ID, "Qu'est-ce que le chunking ?", new RecordingStream());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        String prompt = captor.getValue().getContents();
        assertThat(prompt).contains("cours.pdf").contains("page 12").contains("Le chunking découpe");
        assertThat(prompt).contains("Qu'est-ce que le chunking ?");
    }

    @Test
    void answersWithoutTheModelWhenNothingIsRetrieved() {
        givenProject();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        RecordingStream stream = new RecordingStream();
        askService.ask(PROJECT_ID, "question hors corpus", stream);

        assertThat(stream.tokens).containsExactly(AskService.NOT_FOUND);
        assertThat(stream.sources).isEmpty();
        assertThat(stream.done).isTrue();
        verifyNoInteractions(chatModel);
    }

    @Test
    void reportsProviderFailuresInsteadOfAnEmptyAnswer() {
        givenProject();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk()));
        when(chatModel.stream(any(Prompt.class)))
                .thenReturn(Flux.error(new RuntimeException("402: billing_no_api_budget_configured")));

        RecordingStream stream = new RecordingStream();
        askService.ask(PROJECT_ID, "question", stream);

        assertThat(stream.error).contains("billing");
        assertThat(stream.done).isTrue();
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void refusesAnUnknownProject() {
        when(projects.existsById(PROJECT_ID)).thenReturn(false);

        assertThatThrownBy(() -> askService.ask(PROJECT_ID, "question", new RecordingStream()))
                .isInstanceOf(ProjectNotFoundException.class);
    }

    private void givenProject() {
        when(projects.existsById(PROJECT_ID)).thenReturn(true);
    }

    private static Document chunk() {
        return new Document(
                "chunk-1",
                "Le chunking découpe un document en morceaux de taille bornée.",
                Map.of(
                        "documentId",
                        "d1",
                        "filename",
                        "cours.pdf",
                        "page_number",
                        12,
                        "chunkIndex",
                        3,
                        "distance",
                        0.2));
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static final class RecordingStream implements AskStream {

        private final List<String> tokens = new ArrayList<>();
        private List<Source> sources = List.of();
        private String error;
        private boolean done;

        @Override
        public void token(String text) {
            tokens.add(text);
        }

        @Override
        public void sources(List<Source> sources) {
            this.sources = sources;
        }

        @Override
        public void error(String message) {
            this.error = message;
        }

        @Override
        public void done() {
            this.done = true;
        }
    }
}
