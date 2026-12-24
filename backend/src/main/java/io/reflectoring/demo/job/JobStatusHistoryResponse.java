package io.reflectoring.demo.job;

import java.time.Instant;

public record JobStatusHistoryResponse(JobStatus status, Instant changedAt) {
}
