package io.github.maximeclaisse.rag.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores original uploads under {@code app.storage.dir} (a volume in docker compose).
 *
 * <p>The path is built from our own ids, never from the client filename: {@code
 * {projectId}/{documentId}.{ext}}. The client name is kept in the database for display only, which
 * removes any path-traversal concern.
 */
@Service
public class FileStorage {

    private static final Pattern SAFE_EXTENSION = Pattern.compile("[a-z0-9]{1,10}");

    private final Path root;

    public FileStorage(@Value("${app.storage.dir:uploads}") String directory) {
        this.root = Paths.get(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage directory " + root, e);
        }
    }

    /** Returns the path relative to the storage root, to be persisted on the document. */
    public String store(UUID projectId, UUID documentId, String originalFilename, MultipartFile file) {
        String extension = extension(originalFilename);
        String relative = projectId + "/" + documentId + (extension.isEmpty() ? "" : "." + extension);
        Path target = resolve(relative);
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot store " + originalFilename, e);
        }
        return relative;
    }

    public Path resolve(String relativePath) {
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("Path escapes the storage root: " + relativePath);
        }
        return resolved;
    }

    public void delete(String relativePath) {
        if (relativePath == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relativePath));
        } catch (IOException e) {
            // A leftover file is not worth failing the request for.
        }
    }

    static String extension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        String candidate = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        return SAFE_EXTENSION.matcher(candidate).matches() ? candidate : "";
    }
}
