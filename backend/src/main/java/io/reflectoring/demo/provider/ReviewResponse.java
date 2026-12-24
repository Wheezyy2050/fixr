package io.reflectoring.demo.provider;

import java.time.Instant;

public record ReviewResponse(Long id, int rating, String comment, String customerName, Instant createdAt) {
}
