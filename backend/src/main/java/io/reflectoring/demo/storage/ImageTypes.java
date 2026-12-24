package io.reflectoring.demo.storage;

/** Detects the real image type from magic bytes. Never trusts a filename or client type. */
public final class ImageTypes {

    public record Detected(String contentType, String extension) {
    }

    private ImageTypes() {
    }

    public static Detected detect(byte[] bytes) {
        if (isJpeg(bytes)) return new Detected("image/jpeg", "jpg");
        if (isPng(bytes)) return new Detected("image/png", "png");
        if (isWebp(bytes)) return new Detected("image/webp", "webp");
        return null;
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
}
