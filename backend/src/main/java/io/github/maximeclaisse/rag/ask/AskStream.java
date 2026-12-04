package io.github.maximeclaisse.rag.ask;

/** Where the answer is written to. Decouples the streaming logic from the HTTP transport. */
public interface AskStream {

    /** An incremental piece of the answer. */
    void token(String text);

    /** The chunks the answer is grounded on, sent once the answer is complete. */
    void sources(java.util.List<Source> sources);

    /** A provider or processing failure, reported to the client instead of an empty answer. */
    void error(String message);

    /** The end of the stream. */
    void done();

    /** A source chunk, as shown under the answer. */
    record Source(
            int index,
            String documentId,
            String filename,
            Integer page,
            Integer chunkIndex,
            Double score,
            String excerpt) {}
}
