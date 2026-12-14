package com.mailforge.backend.template;

import java.time.Instant;

/** Версия шаблона в списке (без текста письма). */
public record TemplateVersionSummary(Long id, int versionNo, Long createdBy, Instant createdAt) {

    public static TemplateVersionSummary from(TemplateVersion v) {
        return new TemplateVersionSummary(v.getId(), v.getVersionNo(), v.getCreatedBy(), v.getCreatedAt());
    }
}