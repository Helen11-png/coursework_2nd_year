package com.mailforge.backend.client;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.common.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/**
 * Клиенты. Права по ролям (проверка будет в задаче #40):
 * чтение MARKETER, ADMIN, ANALYST; запись MARKETER, ADMIN.
 */
@RestController
@RequestMapping("/api/clients")
public class ClientController {

    private final ClientService service;

    public ClientController(ClientService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Список клиентов",
            description = "Роли: MARKETER, ADMIN, ANALYST. Пагинация page (с 0) и size (1-100, по умолчанию 20), "
                    + "поиск q по части email или имени, includeArchived=true показывает архивных.")
    public PageResponse<ClientResponse> list(@RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "false") boolean includeArchived,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return service.list(q, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Один клиент", description = "Роли: MARKETER, ADMIN, ANALYST.")
    public ClientResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать клиента",
            description = "Роли: MARKETER, ADMIN. 409 EMAIL_TAKEN, если email уже есть (без учёта регистра).")
    public ClientResponse create(@Valid @RequestBody ClientRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Изменить клиента",
            description = "Роли: MARKETER, ADMIN. Архивного клиента изменить нельзя (409 CLIENT_ARCHIVED).")
    public ClientResponse update(@PathVariable Long id, @Valid @RequestBody ClientRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "Архивировать клиента",
            description = "Роли: MARKETER, ADMIN. Повторный вызов не ошибка.")
    public ClientResponse archive(@PathVariable Long id) {
        return service.archive(id);
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Вернуть клиента из архива",
            description = "Роли: MARKETER, ADMIN. Повторный вызов не ошибка.")
    public ClientResponse restore(@PathVariable Long id) {
        return service.restore(id);
    }
}