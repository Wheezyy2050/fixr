package io.reflectoring.demo.auth;

public record LoginResponse(String token, UserResponse user) {
}