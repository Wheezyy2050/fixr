package io.reflectoring.demo.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Keeps photo bytes on the local disk under {@code app.uploads.dir}. Files live
 * in a {@code job-photos/} subfolder so the legacy public image handler (which
 * only reads the upload root) can never serve them. Keys are UUID-based names,
 * and every resolved path is checked to stay inside the photo root, so a
 * hostile key can never escape it.
 */
@Service
public class LocalPhotoStorageService implements PhotoStorageService {

    private static final Pattern KEY = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)");

    private final Path root;

    public LocalPhotoStorageService(@Value("${app.uploads.dir:./uploads}") String dir) {
        Path base = Path.of(dir).toAbsolutePath().normalize();
        this.root = base.resolve("job-photos").normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create the upload folder", e);
        }
    }

    @Override
    public String save(byte[] content, String extension) {
        String key = UUID.randomUUID() + "." + extension;
        Path target = resolve(key);
        try {
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not save the photo");
        }
        return key;
    }

    @Override
    public byte[] load(String storageKey) {
        Path file = resolve(storageKey);
        if (!Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the photo");
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException ignored) {
            /* A leftover file is harmless; the database row is the source of truth. */
        }
    }

    /* Normalises and verifies the path, so traversal like ../ is rejected. */
    private Path resolve(String storageKey) {
        if (storageKey == null || !KEY.matcher(storageKey).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        Path path = root.resolve(storageKey).normalize();
        if (!path.startsWith(root)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return path;
    }
}
