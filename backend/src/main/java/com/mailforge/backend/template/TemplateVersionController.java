package com.mailforge.backend.template;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

/** Версии шаблона (FR-06). Чтение доступно любому вошедшему пользователю. */
@RestController
@RequestMapping("/api/templates/{id}/versions")
public class TemplateVersionController {

    private final TemplateVersionService service;

    public TemplateVersionController(TemplateVersionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Версии шаблона",
            description = "Роли: MARKETER, ADMIN, ANALYST. Новые сверху, без текста письма. "
                    + "Версия создаётся при создании кампании.")
    public List<TemplateVersionSummary> list(@PathVariable Long id) {
        return service.list(id);
    }

    @GetMapping("/{versionNo}")
    @Operation(summary = "Одна версия шаблона", description = "Роли: MARKETER, ADMIN, ANALYST. С текстом письма.")
    public TemplateVersionDetails get(@PathVariable Long id, @PathVariable int versionNo) {
        return service.get(id, versionNo);
    }

    @PostMapping("/{versionNo}/restore")
    @Operation(summary = "Вернуть текст шаблона к версии",
            description = "Роли: MARKETER, ADMIN. Текст письма шаблона заменяется текстом версии, "
                    + "название не меняется, новая версия не создаётся. Архивный шаблон: 409 TEMPLATE_ARCHIVED.")
    public TemplateDetails restore(@PathVariable Long id, @PathVariable int versionNo) {
        return service.restoreVersion(id, versionNo);
    }
}