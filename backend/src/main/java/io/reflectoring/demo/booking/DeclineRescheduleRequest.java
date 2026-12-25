package io.reflectoring.demo.booking;

import jakarta.validation.constraints.Size;

public record DeclineRescheduleRequest(@Size(max = 300) String reason) {
}
