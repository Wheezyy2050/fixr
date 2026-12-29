package io.reflectoring.demo.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FileStorageService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private final Path root;

    public FileStorageService(@Value("${app.upload-dir:uploads}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create upload folder " + root, e);
        }
    }

    /** Checks every file first, then saves them all. Returns the stored filenames. */
    public List<String> storeAll(List<MultipartFile> files) {
        List<String> extensions = new ArrayList<>();
        for (MultipartFile file : files) {
            extensions.add(detectExtension(file));
        }

        List<String> saved = new ArrayList<>();
        try {
            for (int i = 0; i < files.size(); i++) {
                String name = UUID.randomUUID() + "." + extensions.get(i);
                try (InputStream in = files.get(i).getInputStream()) {
                    Files.copy(in, root.resolve(name));
                }
                saved.add(name);
            }
        } catch (IOException e) {
            saved.forEach(this::deleteQuietly);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the photos");
        }
        return saved;
    }

    public Path path(String filename) {
        Path p = root.resolve(filename).normalize();
        if (!p.startsWith(root)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return p;
    }

    /** Removes one legacy/chat attachment if it exists; traversal is rejected. */
    public void deleteQuietly(String filename) {
        if (filename == null || filename.isBlank()) return;
        try {
            Path path = path(filename);
            Files.deleteIfExists(path);
        } catch (IOException | ResponseStatusException ignored) {
        }
    }

    private String detectExtension(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each photo must be 5 MB or less");
        }

        byte[] h = new byte[12];
        try (InputStream in = file.getInputStream()) {
            if (in.readNBytes(h, 0, 12) < 12) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a valid image");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the file");
        }

        if ((h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if ((h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
            return "png";
        }
        if (h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return "webp";
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPG, PNG or WebP photos are allowed");
    }
}