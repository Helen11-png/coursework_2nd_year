package com.mailforge.backend.client;

import java.time.Instant;

public record ClientResponse(
        Long id,
        String email,
        String fullName,
        boolean consentFlag,
        Instant consentAt,
        boolean archived,
        Instant createdAt) {

    public static ClientResponse from(Client c) {
        return new ClientResponse(c.getId(), c.getEmail(), c.getFullName(),
                c.isConsentFlag(), c.getConsentAt(), c.isArchived(), c.getCreatedAt());
    }
}