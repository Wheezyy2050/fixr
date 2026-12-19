package io.reflectoring.demo.verification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeclineRequest(@NotBlank @Size(max = 500) String note) {
}
