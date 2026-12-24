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
import java.util.regex.Pattern;

/** Private storage for verification documents. Nothing here is served publicly. */
@Service
public class DocumentStorageService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private static final Pattern NAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp|pdf)");

    private final Path root;

    public DocumentStorageService(@Value("${app.private-upload-dir:private-uploads}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create private upload folder " + root, e);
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
            deleteAll(saved);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the documents");
        }
        return saved;
    }

    public Path path(String filename) {
        if (!NAME.matcher(filename).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        Path p = root.resolve(filename).normalize();
        if (!p.startsWith(root)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return p;
    }

    public void deleteAll(List<String> filenames) {
        for (String name : filenames) {
            try {
                Files.deleteIfExists(root.resolve(name));
            } catch (IOException ignored) {
            }
        }
    }

    private String detectExtension(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each document must be 5 MB or smaller");
        }

        byte[] h = new byte[12];
        try (InputStream in = file.getInputStream()) {
            if (in.readNBytes(h, 0, 12) < 12) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a valid document");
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
        if (h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F' && h[4] == '-') {
            return "pdf";
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use JPG, PNG, WebP, or PDF files");
    }
}