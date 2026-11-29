package com.mailforge.backend.auth;

public record UserResponse(long id, String email, String fullName, String role) {

    public static UserResponse from(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getFullName(), user.getRole());
    }
}