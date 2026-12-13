package com.mailforge.backend.template;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;

@Service
public class TemplateService {

    private final TemplateRepository templates;
    private final CurrentUserProvider currentUser;
    private final AuditService audit;

    public TemplateService(TemplateRepository templates, CurrentUserProvider currentUser, AuditService audit) {
        this.templates = templates;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TemplateSummary> list(boolean includeArchived) {
        List<Template> found = includeArchived
                ? templates.findAllByOrderByIdAsc()
                : templates.findByArchivedFalseOrderByIdAsc();
        return found.stream().map(TemplateSummary::from).toList();
    }

    @Transactional(readOnly = true)
    public TemplateDetails get(Long id) {
        return TemplateDetails.from(find(id));
    }

    @Transactional
    public TemplateDetails create(TemplateRequest request) {
        Template template = new Template(request.name().strip(), request.htmlBody(),
                currentUser.currentUserId());
        Template saved = templates.save(template);
        audit.record("TEMPLATE_CREATED", "TEMPLATE", saved.getId(), Map.of("name", saved.getName()));
        return TemplateDetails.from(saved);
    }

    @Transactional
    public TemplateDetails update(Long id, TemplateRequest request) {
        Template template = find(id);
        if (template.isArchived()) {
            throw ApiException.conflict("TEMPLATE_ARCHIVED", "Архивный шаблон нельзя изменять");
        }
        template.setName(request.name().strip());
        template.setHtmlBody(request.htmlBody());
        Template saved = templates.saveAndFlush(template);
        audit.record("TEMPLATE_UPDATED", "TEMPLATE", saved.getId(), Map.of("name", saved.getName()));
        return TemplateDetails.from(saved);
    }

    @Transactional
    public TemplateDetails archive(Long id) {
        Template template = find(id);
        boolean changed = !template.isArchived();
        template.setArchived(true);
        Template saved = templates.saveAndFlush(template);
        if (changed) {
            audit.record("TEMPLATE_ARCHIVED", "TEMPLATE", saved.getId(), Map.of("name", saved.getName()));
        }
        return TemplateDetails.from(saved);
    }

    @Transactional
    public TemplateDetails restore(Long id) {
        Template template = find(id);
        boolean changed = template.isArchived();
        template.setArchived(false);
        Template saved = templates.saveAndFlush(template);
        if (changed) {
            audit.record("TEMPLATE_RESTORED", "TEMPLATE", saved.getId(), Map.of("name", saved.getName()));
        }
        return TemplateDetails.from(saved);
    }

    private Template find(Long id) {
        return templates.findById(id).orElseThrow(() -> ApiException.notFound("Шаблон"));
    }
}