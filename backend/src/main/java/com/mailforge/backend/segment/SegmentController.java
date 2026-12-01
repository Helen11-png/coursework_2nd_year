package com.mailforge.backend.segment;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.client.ClientResponse;
import com.mailforge.backend.common.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/**
 * Сегменты. Права по ролям (проверка будет в задаче #40):
 * чтение MARKETER, ADMIN, ANALYST; запись MARKETER, ADMIN.
 */
@RestController
@RequestMapping("/api/segments")
public class SegmentController {

    private final SegmentService service;

    public SegmentController(SegmentService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Список сегментов",
            description = "Роли: MARKETER, ADMIN, ANALYST. Без пагинации, по id по возрастанию.")
    public List<SegmentResponse> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Один сегмент", description = "Роли: MARKETER, ADMIN, ANALYST.")
    public SegmentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать сегмент",
            description = "Роли: MARKETER, ADMIN. Только название и описание, состав задаётся отдельно.")
    public SegmentResponse create(@Valid @RequestBody SegmentRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Изменить сегмент", description = "Роли: MARKETER, ADMIN. Меняет название и описание.")
    public SegmentResponse update(@PathVariable Long id, @Valid @RequestBody SegmentRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить сегмент",
            description = "Роли: MARKETER, ADMIN. Удаляется вместе со связями с клиентами. "
                    + "Если сегмент используется в кампании, 409 SEGMENT_IN_USE.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @GetMapping("/{id}/clients")
    @Operation(summary = "Состав сегмента",
            description = "Роли: MARKETER, ADMIN, ANALYST. Пагинация page (с 0) и size (1-100, по умолчанию 20).")
    public PageResponse<ClientResponse> members(@PathVariable Long id,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.members(id, page, size);
    }

    @PutMapping("/{id}/clients")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Заменить состав сегмента",
            description = "Роли: MARKETER, ADMIN. Заменяет состав целиком. Неверные id (нет такого клиента "
                    + "или он в архиве): 400 INVALID_CLIENT_IDS с перечислением.")
    public void replaceMembers(@PathVariable Long id, @Valid @RequestBody SegmentMembersRequest request) {
        service.replaceMembers(id, request);
    }
}