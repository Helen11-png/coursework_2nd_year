package com.mailforge.backend.clientimport;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/** Импорт клиентов через API. Первый потребитель — обработка 1С «Выгрузка клиентов в MailForge». */
@RestController
@RequestMapping("/api/clients")
public class ClientImportController {

    private final ClientImportService service;

    public ClientImportController(ClientImportService service) {
        this.service = service;
    }

    @PostMapping("/import")
    @Operation(summary = "Импорт клиентов",
            description = "Роли: MARKETER, ADMIN. До " + ClientImportService.MAX_CLIENTS + " клиентов за запрос. "
                    + "dryRun=true только проверяет и ничего не сохраняет. Повтор с тем же requestId возвращает "
                    + "отчёт первого запроса. Отклонённые клиенты перечислены в errors, остальные сохраняются. "
                    + "Контракт: 1c/docs/import-format.md.")
    public ClientImportReport importClients(@RequestParam(defaultValue = "false") boolean dryRun,
                                            @Valid @RequestBody ClientImportRequest request) {
        return service.importClients(request, dryRun);
    }
}
