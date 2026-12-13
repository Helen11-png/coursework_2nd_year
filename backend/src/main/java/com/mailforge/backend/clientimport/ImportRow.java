package com.mailforge.backend.clientimport;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mailforge.backend.client.EmailRules;

import tools.jackson.databind.JsonNode;

/**
 * Один клиент из запроса импорта после разбора и проверки формата.
 * Проверки, которым нужна база (дубль в запросе, клиент уже есть), делает сервис.
 */
record ImportRow(
        int index,
        String rawEmail,
        String email,
        String fullName,
        boolean consent,
        LocalDate consentDate,
        List<String> segments,
        ClientImportReport.RowError error) {

    static final int MAX_NAME_LENGTH = 200;
    static final int MAX_SEGMENT_NAME_LENGTH = 100;

    boolean rejected() { return error != null; }

    ImportRow reject(String code, String message) {
        return new ImportRow(index, rawEmail, email, fullName, consent, consentDate, segments,
                new ClientImportReport.RowError(index, rawEmail, code, message));
    }

    /** Ключ для поиска сегмента: обрезка по краям и нижний регистр. */
    static String segmentKey(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    /** Разбирает клиента. Проверки идут по порядку полей, в отчёт попадает первая найденная ошибка. */
    static ImportRow parse(int index, JsonNode node) {
        JsonNode emailNode = node.get("email");
        String rawEmail = (emailNode == null || emailNode.isNull()) ? null : text(emailNode);
        ImportRow row = new ImportRow(index, rawEmail, null, null, false, null, List.of(), null);

        String email = EmailRules.normalize(rawEmail);
        if (email == null) {
            return row.reject("EMAIL_REQUIRED", "Не указан email");
        }
        if (length(email) > EmailRules.MAX_LENGTH) {
            return row.reject("EMAIL_TOO_LONG", "Email длиннее " + EmailRules.MAX_LENGTH + " символов");
        }
        if (!EmailRules.isValid(email)) {
            return row.reject("EMAIL_INVALID", "Неверный формат email");
        }

        JsonNode consentNode = node.get("consent");
        if (consentNode == null || !consentNode.isBoolean()) {
            return withEmail(row, email).reject("CONSENT_REQUIRED", "Поле consent обязательно: true или false");
        }

        LocalDate consentDate;
        try {
            consentDate = parseDate(node.get("consent_date"));
        } catch (DateTimeException | IllegalArgumentException e) {
            return withEmail(row, email).reject("DATE_INVALID", "Дата согласия должна быть в формате ГГГГ-ММ-ДД");
        }

        JsonNode nameNode = node.get("full_name");
        String fullName = isEmpty(nameNode) ? null : text(nameNode).strip();
        if (fullName != null && fullName.isEmpty()) {
            fullName = null;
        }
        if (fullName != null && length(fullName) > MAX_NAME_LENGTH) {
            return withEmail(row, email).reject("NAME_TOO_LONG", "Имя длиннее " + MAX_NAME_LENGTH + " символов");
        }

        JsonNode segmentsNode = node.get("segments");
        List<String> segments = new ArrayList<>();
        if (segmentsNode != null && !segmentsNode.isNull()) {
            if (!segmentsNode.isArray()) {
                return withEmail(row, email).reject("SEGMENTS_INVALID", "Поле segments должно быть массивом строк");
            }
            Map<String, String> unique = new LinkedHashMap<>();
            for (JsonNode item : segmentsNode) {
                if (!item.isString()) {
                    return withEmail(row, email).reject("SEGMENTS_INVALID", "Поле segments должно быть массивом строк");
                }
                String name = item.stringValue().strip();
                if (name.isEmpty() || length(name) > MAX_SEGMENT_NAME_LENGTH) {
                    return withEmail(row, email).reject("SEGMENT_NAME_INVALID",
                            "Название сегмента пустое или длиннее " + MAX_SEGMENT_NAME_LENGTH + " символов");
                }
                unique.putIfAbsent(segmentKey(name), name);
            }
            segments.addAll(unique.values());
        }

        return new ImportRow(index, rawEmail, email, fullName, consentNode.booleanValue(),
                consentDate, List.copyOf(segments), null);
    }

    private static ImportRow withEmail(ImportRow row, String email) {
        return new ImportRow(row.index, row.rawEmail, email, null, false, null, List.of(), null);
    }

    private static LocalDate parseDate(JsonNode node) {
        if (isEmpty(node)) {
            return null;
        }
        if (!node.isString()) {
            throw new IllegalArgumentException("not a string");
        }
        return LocalDate.parse(node.stringValue().strip(), DateTimeFormatter.ISO_LOCAL_DATE);
    }

    /** null, отсутствующее поле и пустая строка считаются «не указано». */
    private static boolean isEmpty(JsonNode node) {
        return node == null || node.isNull() || (node.isString() && node.stringValue().isBlank());
    }

    /** Строка как есть, число или другой простой тип — его текстом, объект или массив — JSON-текстом. */
    private static String text(JsonNode node) {
        return node.isString() ? node.stringValue() : node.toString();
    }

    private static int length(String value) {
        return value.codePointCount(0, value.length());
    }
}
