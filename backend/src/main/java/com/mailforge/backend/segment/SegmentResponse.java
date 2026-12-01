package com.mailforge.backend.segment;

import java.time.Instant;

public record SegmentResponse(Long id, String name, String description, Long createdBy, Instant createdAt) {

    public static SegmentResponse from(Segment s) {
        return new SegmentResponse(s.getId(), s.getName(), s.getDescription(), s.getCreatedBy(), s.getCreatedAt());
    }
}