package com.mailforge.backend.common;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Страница результатов в стабильном формате для фронтенда. */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

    public static final int MAX_SIZE = 100;

    public static <T> PageResponse<T> from(Page<T> p) {
        return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(),
                p.getTotalElements(), p.getTotalPages());
    }

    /** Проверяет page и size (вне диапазона даёт 400 INVALID_PARAMETER) и собирает Pageable. */
    public static Pageable pageable(int page, int size, Sort sort) {
        if (page < 0) {
            throw ApiException.badRequest("INVALID_PARAMETER", "Параметр page не может быть меньше 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw ApiException.badRequest("INVALID_PARAMETER", "Параметр size должен быть от 1 до " + MAX_SIZE);
        }
        return PageRequest.of(page, size, sort);
    }
}