package io.reflectoring.demo.provider;

public record ProfileResponse(
        Long id,
        Long userId,
        String fullName,
        Trade trade,
        String area,
        String bio,
        Integer yearsExperience,
        boolean verified) {
}