package com.mailforge.backend.clientimport;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.client.Client;
import com.mailforge.backend.client.ClientRepository;
import com.mailforge.backend.common.ApiException;
import com.mailforge.backend.segment.Segment;
import com.mailforge.backend.segment.SegmentRepository;
import com.mailforge.backend.template.CurrentUserProvider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Импорт клиентов через API (контракт: 1c/docs/import-format.md).
 * Корректные клиенты сохраняются, отклонённые попадают в отчёт и не мешают остальным.
 */
@Service
public class ClientImportService {

    public static final int MAX_CLIENTS = 10_000;

    /** Сколько email отправляем в базу одним запросом при поиске существующих клиентов. */
    private static final int LOOKUP_CHUNK = 1_000;

    private final AuditService audit;
    private final ClientRepository clients;
    private final SegmentRepository segments;
    private final ImportBatchRepository batches;
    private final CurrentUserProvider currentUser;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public ClientImportService(AuditService audit, ClientRepository clients, SegmentRepository segments, ImportBatchRepository batches,
                               CurrentUserProvider currentUser, JdbcTemplate jdbc, JsonMapper json) {
        this.audit = audit;
        this.clients = clients;
        this.segments = segments;
        this.batches = batches;
        this.currentUser = currentUser;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public ClientImportReport importClients(ClientImportRequest request, boolean dryRun) {
        if (request.clients().size() > MAX_CLIENTS) {
            throw ApiException.badRequest("IMPORT_TOO_LARGE",
                    "За один запрос можно передать не больше " + MAX_CLIENTS + " клиентов");
        }
        Long userId = currentUser.currentUserId();

        // Повтор уже выполненного запроса: возвращаем первый отчёт и ничего не меняем.
        if (!dryRun) {
            var previous = batches.findByRequestId(request.requestId());
            if (previous.isPresent()) {
                return readReport(previous.get());
            }
        }

        List<ImportRow> rows = validate(request.clients());
        List<ImportRow> accepted = rows.stream().filter(r -> !r.rejected()).toList();
        List<ClientImportReport.RowError> errors = rows.stream()
                .filter(ImportRow::rejected).map(ImportRow::error).toList();

        if (dryRun) {
            return new ClientImportReport(null, request.requestId(), true,
                    rows.size(), accepted.size(), errors.size(), errors);
        }

        ImportBatch batch = new ImportBatch("api:" + request.source(), ImportBatch.FORMAT_API,
                rows.size(), userId, request.requestId());
        try {
            batches.saveAndFlush(batch);
            saveClients(accepted, batch.getId(), userId);
        } catch (DataIntegrityViolationException e) {
            // Параллельный запрос с тем же requestId или тот же email успели сохранить раньше нас.
            throw ApiException.conflict("IMPORT_CONFLICT",
                    "Данные изменились во время импорта, повторите запрос с тем же requestId");
        }

        ClientImportReport report = new ClientImportReport(batch.getId(), request.requestId(), false,
                rows.size(), accepted.size(), errors.size(), errors);
        batch.complete(accepted.size(), errors.size(), json.writeValueAsString(report));
        batches.flush();

        audit.record("CLIENTS_IMPORTED", "IMPORT_BATCH", batch.getId(),
                Map.of("source", request.source(), "total", rows.size(),
                        "accepted", accepted.size(), "rejected", errors.size()));

        return report;
    }

    /**
     * Проверка формата каждой строки, затем дубли внутри запроса и клиенты, которые уже есть в базе.
     * Ошибка по email важнее ошибок остальных полей, поэтому заменяет их.
     */
    private List<ImportRow> validate(List<JsonNode> nodes) {
        List<ImportRow> rows = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) {
            JsonNode node = nodes.get(i);
            if (node == null || !node.isObject()) {
                throw ApiException.badRequest("VALIDATION_ERROR",
                        "Клиент №" + (i + 1) + " должен быть JSON-объектом");
            }
            rows.add(ImportRow.parse(i + 1, node));
        }

        Map<String, Client> existing = findExisting(rows);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            ImportRow row = rows.get(i);
            if (row.email() == null) {
                continue;   // email не прошёл проверку формата
            }
            if (!row.rejected() && !seen.add(row.email())) {
                rows.set(i, row.reject("EMAIL_DUPLICATE_IN_REQUEST",
                        "Email уже встречается выше в этом запросе"));
                continue;
            }
            Client client = existing.get(row.email());
            if (client != null) {
                String message = client.isArchived()
                        ? "Клиент с таким email уже есть в архиве, восстановите его"
                        : "Клиент с таким email уже есть";
                rows.set(i, row.reject("EMAIL_ALREADY_EXISTS", message));
            }
        }
        return rows;
    }

    private Map<String, Client> findExisting(List<ImportRow> rows) {
        List<String> emails = rows.stream().map(ImportRow::email).filter(e -> e != null).distinct().toList();
        Map<String, Client> found = new HashMap<>();
        for (int from = 0; from < emails.size(); from += LOOKUP_CHUNK) {
            List<String> chunk = emails.subList(from, Math.min(from + LOOKUP_CHUNK, emails.size()));
            for (Client c : clients.findAllByEmailIn(chunk)) {
                found.put(c.getEmail().toLowerCase(Locale.ROOT), c);
            }
        }
        return found;
    }

    private void saveClients(List<ImportRow> accepted, Long batchId, Long userId) {
        Map<String, Long> segmentIds = resolveSegments(accepted, userId);
        Instant now = Instant.now();

        List<Object[]> links = new ArrayList<>();
        for (ImportRow row : accepted) {
            Instant consentAt = null;
            if (row.consent()) {
                consentAt = row.consentDate() == null ? now : row.consentDate().atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            Client client = new Client(row.email(), row.fullName(), row.consent(), consentAt);
            client.setImportBatchId(batchId);
            clients.save(client);
            for (String name : row.segments()) {
                links.add(new Object[] {segmentIds.get(ImportRow.segmentKey(name)), client.getId()});
            }
        }
        clients.flush();

        // Связи пишем пачкой: через коллекцию Segment.clients пришлось бы загружать весь состав сегмента.
        jdbc.batchUpdate("INSERT INTO segment_clients (segment_id, client_id) VALUES (?, ?)", links);
    }

    /**
     * Название сегмента ищется без учёта регистра и пробелов по краям; при нескольких совпадениях
     * берётся сегмент с наименьшим id. Если сегмента нет, он создаётся от имени текущего пользователя.
     */
    private Map<String, Long> resolveSegments(List<ImportRow> accepted, Long userId) {
        Map<String, Long> ids = new HashMap<>();
        for (Segment s : segments.findAllByOrderByIdAsc()) {
            ids.putIfAbsent(ImportRow.segmentKey(s.getName()), s.getId());
        }
        for (ImportRow row : accepted) {
            for (String name : row.segments()) {
                String key = ImportRow.segmentKey(name);
                if (!ids.containsKey(key)) {
                    Segment created = segments.save(new Segment(name, null, userId));
                    ids.put(key, created.getId());
                }
            }
        }
        return ids;
    }

    private ClientImportReport readReport(ImportBatch batch) {
        return json.readValue(batch.getReport(), ClientImportReport.class);
    }
}
