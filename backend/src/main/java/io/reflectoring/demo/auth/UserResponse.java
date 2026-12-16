package io.reflectoring.demo.auth;

import io.reflectoring.demo.user.Role;

public record UserResponse(Long id, String fullName, String email, Role role) {
}