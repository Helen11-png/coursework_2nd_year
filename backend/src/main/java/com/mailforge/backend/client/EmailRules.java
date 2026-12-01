package com.mailforge.backend.client;

import java.util.Locale;
import java.util.regex.Pattern;

/** Правила email, общие для CRUD клиентов и будущего импорта. */
public final class EmailRules {

    public static final int MAX_LENGTH = 254;
    public static final String PATTERN = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$";

    private static final Pattern COMPILED = Pattern.compile(PATTERN);

    private EmailRules() {}

    /** Обрезает пробелы и приводит к нижнему регистру. Пустое значение превращает в null. */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        return value.isEmpty() ? null : value;
    }

    /** Проверяет уже нормализованный email: длина и формат. */
    public static boolean isValid(String normalized) {
        return normalized != null
                && normalized.length() <= MAX_LENGTH
                && COMPILED.matcher(normalized).matches();
    }
}