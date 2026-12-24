package io.reflectoring.demo.booking;

import jakarta.validation.constraints.Size;

public record DeclinePriceRequest(
        @Size(max = 300) String reason) {
}
