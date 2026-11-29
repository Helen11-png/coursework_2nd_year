package com.mailforge.backend.auth;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "не должно быть пустым") String email,
        @NotBlank(message = "не должно быть пустым") String password) {
}