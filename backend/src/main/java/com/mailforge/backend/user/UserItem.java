package com.mailforge.backend.user;

import java.time.Instant;

/** Пользователь в списке и в ответах API. Хеш пароля наружу не отдаётся никогда. */
public record UserItem(Long id, String email, String fullName, String role, boolean active, Instant createdAt) { }