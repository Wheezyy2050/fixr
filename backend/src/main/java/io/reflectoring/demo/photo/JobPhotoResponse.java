package io.reflectoring.demo.photo;

import java.time.Instant;

/**
 * Photo metadata for the API. {@code url} points at the authenticated content
 * endpoint; {@code canDelete} tells the caller whether they uploaded it.
 */
public record JobPhotoResponse(
        Long id,
        JobPhotoKind kind,
        String contentType,
        long sizeBytes,
        Instant createdAt,
        String url,
        boolean canDelete) {
}
