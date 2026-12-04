package io.github.maximeclaisse.rag.document;

public class UnsupportedDocumentTypeException extends RuntimeException {

    public UnsupportedDocumentTypeException(String filename) {
        super("Unsupported document type: " + filename + " (expected .pdf, .txt or .md)");
    }
}
