package com.mailforge.backend.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/** Пользователи и роли (FR-03, UC-4). Все методы только для ADMIN. */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Список пользователей", description = "Роли: ADMIN. Хеш пароля не возвращается.")
    public List<UserItem> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать пользователя",
            description = "Роли: ADMIN. 409 EMAIL_TAKEN, если email уже занят (без учёта регистра). 400 INVALID_ROLE для неизвестной роли.")
    public UserItem create(@Valid @RequestBody UserRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}/role")
    @Operation(summary = "Назначить роль",
            description = "Роли: ADMIN. Пишет USER_ROLE_CHANGED в аудит. "
                    + "Снять роль ADMIN с последнего активного администратора нельзя: 409 LAST_ADMIN. Неизвестная роль: 400 INVALID_ROLE.")
    public UserItem changeRole(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        return service.changeRole(id, request.role());
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "Отключить пользователя",
            description = "Роли: ADMIN. Отключённый пользователь не может войти. "
                    + "Последнего активного администратора отключить нельзя: 409 LAST_ADMIN. Повтор не ошибка.")
    public UserItem disable(@PathVariable Long id) {
        return service.disable(id);
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "Вернуть пользователя", description = "Роли: ADMIN. Повторный вызов не ошибка.")
    public UserItem enable(@PathVariable Long id) {
        return service.enable(id);
    }
}