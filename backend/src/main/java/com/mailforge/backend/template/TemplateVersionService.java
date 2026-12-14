package com.mailforge.backend.template;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;

/** История версий шаблона: чтение и возврат текста к версии (версии создаются при создании кампании). */
@Service
public class TemplateVersionService {

    private final TemplateRepository templates;
    private final TemplateVersionRepository versions;
    private final AuditService audit;

    public TemplateVersionService(TemplateRepository templates, TemplateVersionRepository versions,
                                  AuditService audit) {
        this.templates = templates;
        this.versions = versions;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TemplateVersionSummary> list(Long templateId) {
        requireTemplate(templateId);
        return versions.findByTemplateIdOrderByVersionNoDesc(templateId).stream()
                .map(TemplateVersionSummary::from).toList();
    }

    @Transactional(readOnly = true)
    public TemplateVersionDetails get(Long templateId, int versionNo) {
        requireTemplate(templateId);
        return TemplateVersionDetails.from(findVersion(templateId, versionNo));
    }

    /** Подставляет текст версии в шаблон. Название не меняется, новая версия не создаётся. */
    @Transactional
    public TemplateDetails restoreVersion(Long templateId, int versionNo) {
        Template template = templates.findById(templateId)
                .orElseThrow(() -> ApiException.notFound("Шаблон"));
        if (template.isArchived()) {
            throw ApiException.conflict("TEMPLATE_ARCHIVED", "Архивный шаблон нельзя изменять");
        }
        TemplateVersion version = findVersion(templateId, versionNo);
        template.setHtmlBody(version.getHtmlBody());
        Template saved = templates.saveAndFlush(template);
        audit.record("TEMPLATE_VERSION_RESTORED", "TEMPLATE", templateId, Map.of("versionNo", versionNo));
        return TemplateDetails.from(saved);
    }

    private TemplateVersion findVersion(Long templateId, int versionNo) {
        return versions.findByTemplateIdAndVersionNo(templateId, versionNo)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Версия шаблона не найдена"));
    }

    private void requireTemplate(Long templateId) {
        if (!templates.existsById(templateId)) {
            throw ApiException.notFound("Шаблон");
        }
    }
}