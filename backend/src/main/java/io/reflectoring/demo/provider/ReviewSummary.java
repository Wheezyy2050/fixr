package io.reflectoring.demo.provider;

import java.util.List;

public record ReviewSummary(double average, int count, List<ReviewResponse> items) {
}
