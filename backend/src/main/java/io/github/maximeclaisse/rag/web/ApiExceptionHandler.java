package io.github.maximeclaisse.rag.web;

import io.github.maximeclaisse.rag.document.DocumentBusyException;
import io.github.maximeclaisse.rag.document.DocumentNotFoundException;
import io.github.maximeclaisse.rag.document.InvalidDocumentException;
import io.github.maximeclaisse.rag.document.UnsupportedDocumentTypeException;
import io.github.maximeclaisse.rag.project.ProjectNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** Maps domain exceptions to RFC 7807 ProblemDetail responses, keeping controllers free of that. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ProjectNotFoundException.class)
    ProblemDetail projectNotFound(ProjectNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Project not found", ex.getMessage());
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    ProblemDetail documentNotFound(DocumentNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Document not found", ex.getMessage());
    }

    @ExceptionHandler(DocumentBusyException.class)
    ProblemDetail documentBusy(DocumentBusyException ex) {
        return problem(HttpStatus.CONFLICT, "Document already ingesting", ex.getMessage());
    }

    @ExceptionHandler(InvalidDocumentException.class)
    ProblemDetail invalidDocument(InvalidDocumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid document", ex.getMessage());
    }

    @ExceptionHandler(UnsupportedDocumentTypeException.class)
    ProblemDetail unsupportedDocumentType(UnsupportedDocumentTypeException ex) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported document type", ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail uploadTooLarge(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.PAYLOAD_TOO_LARGE, "Upload too large", "The uploaded file exceeds the size limit");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
