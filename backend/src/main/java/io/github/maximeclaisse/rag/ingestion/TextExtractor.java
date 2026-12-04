package io.github.maximeclaisse.rag.ingestion;

import io.github.maximeclaisse.rag.document.UnsupportedDocumentTypeException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

/**
 * Turns a stored file into embeddable chunks.
 *
 * <p>PDF pages are read with Spring AI's {@link PagePdfDocumentReader}, which keeps a {@code
 * page_number} in the metadata of each page — useful later to cite a page in an answer. Plain text
 * and Markdown are read as UTF-8. Everything then goes through {@link TokenTextSplitter}, which
 * cuts on token boundaries (not characters) so a chunk fits an embedding model's input window.
 */
@Component
public class TextExtractor {

    private final TokenTextSplitter splitter;

    public TextExtractor(@Value("${app.ingestion.chunk-size:800}") int chunkSize) {
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(350)
                .withMinChunkLengthToEmbed(5)
                .withMaxNumChunks(10000)
                .withKeepSeparator(true)
                .build();
    }

    /** Reading and splitting are separate so the pipeline can report each step. */
    public List<Document> read(Path file, String filename) {
        return readPages(file, filename);
    }

    public List<Document> split(List<Document> pages) {
        return splitter.apply(pages);
    }

    private List<Document> readPages(Path file, String filename) {
        String name = filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) {
            return new PagePdfDocumentReader(new FileSystemResource(file)).read();
        }
        if (name.endsWith(".txt") || name.endsWith(".md")) {
            try {
                return List.of(new Document(Files.readString(file, StandardCharsets.UTF_8)));
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read " + filename, e);
            }
        }
        throw new UnsupportedDocumentTypeException(filename);
    }
}
