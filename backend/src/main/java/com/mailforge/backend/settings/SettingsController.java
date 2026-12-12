package com.mailforge.backend.settings;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;

/** Экран настроек (FR-20): чтение и изменение таблицы settings. Только ADMIN. */
@RestController
@RequestMapping("/api/settings")
@PreAuthorize("hasRole('ADMIN')")
public class SettingsController {

    public record SettingItem(String key, String value, String description, int min, int max) { }

    public record SettingRequest(@NotBlank String value) { }

    /** Допустимые ключи: описание и диапазон целого числа. */
    private record Rule(String description, int min, int max) { }

    private static final Map<String, Rule> RULES = Map.of(
            "mock.failure_probability", new Rule("Вероятность сбоя тестовой отправки, %", 0, 100),
            "retry.max_attempts", new Rule("Максимум попыток отправки одного письма", 1, 10),
            "retry.delay_seconds", new Rule("Пауза между попытками, секунд", 0, 3600),
            "kpi.success_threshold", new Rule("Порог KPI: доля успешных отправок, %", 1, 100));

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public SettingsController(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @GetMapping
    public List<SettingItem> list() {
        return jdbc.query("SELECT key, value FROM settings ORDER BY key", (rs, i) -> item(rs.getString("key"), rs.getString("value")));
    }

    @PutMapping("/{key}")
    @Transactional
    public SettingItem update(@PathVariable String key, @Valid @RequestBody SettingRequest body) {
        Rule rule = RULES.get(key);
        List<String> old = jdbc.queryForList("SELECT value FROM settings WHERE key = ?", String.class, key);
        if (rule == null || old.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SETTING_NOT_FOUND", "Настройка не найдена: " + key);
        }
        int number;
        try {
            number = Integer.parseInt(body.value().trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("INVALID_SETTING_VALUE", "Значение должно быть целым числом");
        }
        if (number < rule.min() || number > rule.max()) {
            throw ApiException.badRequest("INVALID_SETTING_VALUE",
                    "Значение должно быть от " + rule.min() + " до " + rule.max());
        }
        jdbc.update("UPDATE settings SET value = ? WHERE key = ?", String.valueOf(number), key);
        audit.record("SETTING_CHANGED", "SETTING", null,
                Map.of("key", key, "old", old.get(0), "new", String.valueOf(number)));
        return item(key, String.valueOf(number));
    }

    private static SettingItem item(String key, String value) {
        Rule r = RULES.get(key);
        return new SettingItem(key, value, r == null ? "" : r.description(), r == null ? 0 : r.min(), r == null ? 0 : r.max());
    }
}
