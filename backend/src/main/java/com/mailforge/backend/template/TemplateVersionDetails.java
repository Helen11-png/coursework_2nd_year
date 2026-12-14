package com.mailforge.backend.template;

import java.time.Instant;

/** Одна версия шаблона с текстом письма. */
public record TemplateVersionDetails(Long id, Long templateId, int versionNo, String htmlBody,
                                     Long createdBy, Instant createdAt) {

    public static TemplateVersionDetails from(TemplateVersion v) {
        return new TemplateVersionDetails(v.getId(), v.getTemplateId(), v.getVersionNo(), v.getHtmlBody(),
                v.getCreatedBy(), v.getCreatedAt());
    }
}