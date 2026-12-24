package io.reflectoring.demo.verification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Private, stricter-than-job-photos storage for verification documents.
 *
 * <p>Bytes live under {@code fixr.verification.upload-dir} (outside
 * {@code src/main/resources/} and never mixed with job photos or the legacy
 * verification folder). Keys are UUID-based, every resolved path is checked to
 * stay inside the root, and only magic-byte-validated JPG/PNG/WebP/PDF files up
 * to 10 MB are accepted. The service never exposes the filesystem path.</p>
 */
@Service
public class VerificationVaultService {

    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Pattern KEY = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp|pdf)");

    private final Path root;

    public VerificationVaultService(
            @Value("${fixr.verification.upload-dir:verification-uploads}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create the verification upload folder", e);
        }
    }

    public record StoredFile(String storageKey, String contentType, long sizeBytes, String sha256) {
    }

    /** Validates type and size first, then writes one UUID-named file. */
    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a document to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw tooLarge();
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the document");
        }
        if (content.length > MAX_BYTES) {
            throw tooLarge();
        }

        Detected detected = detect(content);
        String storageKey = UUID.randomUUID() + "." + detected.extension();
        Path target = resolve(storageKey);
        try {
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not save the document");
        }
        return new StoredFile(storageKey, detected.contentType(), content.length, sha256(content));
    }

    public byte[] load(String storageKey) {
        Path file = resolve(storageKey);
        if (!Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the document");
        }
    }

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

    private record Detected(String contentType, String extension) {
    }

    /* Magic bytes only: a client filename or MIME type is never trusted. */
    private static Detected detect(byte[] b) {
        if (isJpeg(b)) return new Detected("image/jpeg", "jpg");
        if (isPng(b)) return new Detected("image/png", "png");
        if (isWebp(b)) return new Detected("image/webp", "webp");
        if (isPdf(b)) return new Detected("application/pdf", "pdf");
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Use JPG, PNG, WebP, or PDF files");
    }

    private static boolean isJpeg(byte[] b) {
        return b != null && b.length >= 3
                && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b != null && b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == '\r' && b[5] == '\n' && (b[6] & 0xFF) == 0x1A && b[7] == '\n';
    }

    private static boolean isWebp(byte[] b) {
        return b != null && b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static boolean isPdf(byte[] b) {
        return b != null && b.length >= 5
                && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                "That document is too large. Use a file of 10 MB or less.");
    }

    private static String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
