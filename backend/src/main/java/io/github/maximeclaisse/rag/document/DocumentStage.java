package io.github.maximeclaisse.rag.document;

/**
 * Pipeline steps, in execution order. The UI renders one step per value; the ordinal is the
 * position in the stepper, so never reorder without updating the frontend.
 */
public enum DocumentStage {
    /** File stored, nothing processed yet. */
    UPLOADED,
    /** Reading the PDF/text and pulling the raw text out. */
    EXTRACTING,
    /** Splitting the text into token-bounded chunks. */
    CHUNKING,
    /** Calling the embedding model and writing vectors. */
    EMBEDDING,
    /** All chunks embedded and stored. */
    READY
}
