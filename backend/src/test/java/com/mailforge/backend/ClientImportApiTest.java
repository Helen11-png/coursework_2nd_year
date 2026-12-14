package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.mailforge.backend.auth.AppUser;
import com.mailforge.backend.client.Client;
import com.mailforge.backend.client.ClientRepository;
import com.mailforge.backend.segment.Segment;
import com.mailforge.backend.segment.SegmentRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Те же свойства, что в TemplateApiTest: Spring переиспользует контекст и контейнер с базой.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class ClientImportApiTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";
    private static final String URL = "/api/clients/import";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    private Long adminId;

    @BeforeEach
    void setUp() {
        cleanUp();
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);
    }

    /** Порядок важен: клиенты ссылаются на пакеты импорта, кампании на сегменты. */
    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM campaigns");
        jdbc.update("DELETE FROM segments");
        jdbc.update("DELETE FROM clients");
        jdbc.update("DELETE FROM import_batches");
    }

    private RequestPostProcessor as(String role) {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Пользователь", role, true));
    }

    private ResultActions postImport(String body, boolean dryRun) throws Exception {
        return mockMvc.perform(post(URL).with(as("ADMIN"))
                .param("dryRun", String.valueOf(dryRun))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String request(String requestId, String clientsJson) {
        return """
                {"source": "1C", "requestId": "%s", "clients": %s}
                """.formatted(requestId, clientsJson);
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = ClientImportApiTest.class.getResourceAsStream("/client-import/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private Client client(String email) {
        return clientRepository.findByEmailIgnoreCase(email).orElseThrow();
    }

    private List<String> segmentsOf(String email) {
        return jdbc.queryForList("""
                SELECT s.name FROM segments s
                JOIN segment_clients sc ON sc.segment_id = s.id
                JOIN clients c ON c.id = sc.client_id
                WHERE c.email = ? ORDER BY s.name
                """, String.class, email);
    }

    // ---------- пример из контракта ----------

    @Test
    void sampleRequestGivesReportFromContract() throws Exception {
        clientRepository.saveAndFlush(new Client("aleksandr.ivanov@example.com", "Александр Иванов", false, null));
        Segment vip = segmentRepository.saveAndFlush(new Segment("VIP", null, adminId));

        String body = postImport(resource("api-import-request.json"), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importBatchId").isNumber())
                .andExpect(jsonPath("$.requestId").value("3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f"))
                .andExpect(jsonPath("$.dryRun").value(false))
                .andExpect(jsonPath("$.totalRows").value(20))
                .andExpect(jsonPath("$.acceptedRows").value(10))
                .andExpect(jsonPath("$.rejectedRows").value(10))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode actual = json.readTree(body).get("errors");
        JsonNode expected = json.readTree(resource("api-import-response.json")).get("errors");
        assertThat(actual.size()).isEqualTo(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(actual.get(i).get("index")).isEqualTo(expected.get(i).get("index"));
            assertThat(actual.get(i).get("email")).isEqualTo(expected.get(i).get("email"));
            assertThat(actual.get(i).get("code")).isEqualTo(expected.get(i).get("code"));
        }

        // 10 принятых + 1 существовавший заранее
        assertThat(count("SELECT count(*) FROM clients")).isEqualTo(11);

        Client pavel = client("pavel.orlov@example.com");
        assertThat(pavel.getEmail()).isEqualTo("pavel.orlov@example.com");
        assertThat(pavel.getImportBatchId()).isNotNull();

        Client first = client("duplicate.same@example.com");
        assertThat(first.getFullName()).isEqualTo("Роман Гусев");
        assertThat(first.getConsentAt()).isEqualTo(Instant.parse("2026-05-01T00:00:00Z"));
        assertThat(client("case.test@example.com").getEmail()).isEqualTo("case.test@example.com");

        Client noDate = client("consent.no.date@example.com");
        assertThat(noDate.isConsentFlag()).isTrue();
        assertThat(noDate.getConsentAt()).isAfter(Instant.now().minusSeconds(60));

        Client falseWithDate = client("consent.false.date@example.com");
        assertThat(falseWithDate.isConsentFlag()).isFalse();
        assertThat(falseWithDate.getConsentAt()).isNull();

        assertThat(client("name200@example.com").getFullName()).hasSize(200);
        assertThat(client("quotes.semicolon@example.com").getFullName())
                .isEqualTo("Анна \"Аня\" Кузнецова; отдел продаж");
        assertThat(client("yo.cyrillic@example.com").getFullName()).isEqualTo("Фёкла Ёжикова-Щукина");

        // VIP взят существующий, остальные сегменты созданы от имени пользователя
        assertThat(segmentsOf("many.segments@example.com")).containsExactly("VIP", "Москва", "Новые", "Постоянные");
        assertThat(count("SELECT count(*) FROM segments WHERE lower(name) = 'vip'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM segment_clients WHERE segment_id = ?", vip.getId())).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM segments WHERE created_by = ?", adminId)).isEqualTo(5);
        assertThat(segmentsOf("aleksandr.ivanov@example.com")).isEmpty();

        Map<String, Object> batch = jdbc.queryForMap(
                "SELECT file_name, format, total_rows, accepted_rows, rejected_rows, imported_by, request_id, "
                        + "report->>'acceptedRows' AS report_accepted FROM import_batches");
        assertThat(batch.get("file_name")).isEqualTo("api:1C");
        assertThat(batch.get("format")).isEqualTo("API");
        assertThat(batch.get("total_rows")).isEqualTo(20);
        assertThat(batch.get("accepted_rows")).isEqualTo(10);
        assertThat(batch.get("rejected_rows")).isEqualTo(10);
        assertThat(batch.get("imported_by")).isEqualTo(adminId);
        assertThat(batch.get("request_id")).isEqualTo("3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f");
        assertThat(batch.get("report_accepted")).isEqualTo("10");
    }

    // ---------- dryRun и повтор requestId ----------

    @Test
    void dryRunSavesNothingAndDoesNotTakeRequestId() throws Exception {
        String body = request("req-dry", """
                [{"email": "dry@example.com", "consent": true, "segments": ["Новый сегмент"]},
                 {"email": "bad", "consent": true}]
                """);

        postImport(body, true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importBatchId").doesNotExist())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.acceptedRows").value(1))
                .andExpect(jsonPath("$.rejectedRows").value(1))
                .andExpect(jsonPath("$.errors[0].code").value("EMAIL_INVALID"));

        assertThat(count("SELECT count(*) FROM clients")).isZero();
        assertThat(count("SELECT count(*) FROM segments")).isZero();
        assertThat(count("SELECT count(*) FROM import_batches")).isZero();

        postImport(body, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importBatchId").isNumber())
                .andExpect(jsonPath("$.acceptedRows").value(1));
        assertThat(count("SELECT count(*) FROM clients")).isEqualTo(1);
    }

    @Test
    void repeatedRequestIdReturnsFirstReportAndCreatesNoDuplicates() throws Exception {
        String first = postImport(request("req-repeat", """
                [{"email": "one@example.com", "consent": false, "segments": ["A"]}]
                """), false)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        // Тело другое, но requestId тот же: ничего не меняется, отчёт прежний
        String second = postImport(request("req-repeat", """
                [{"email": "two@example.com", "consent": false}, {"email": "three@example.com", "consent": false}]
                """), false)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(json.readTree(second)).isEqualTo(json.readTree(first));
        assertThat(count("SELECT count(*) FROM clients")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM import_batches")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM segment_clients")).isEqualTo(1);
    }

    // ---------- коды отказа по строкам ----------

    @Test
    void rowLevelErrorsFromManualFiles() throws Exception {
        String longEmail = "a".repeat(243) + "@example.com";   // 255 символов
        String longSegment = "С".repeat(101);
        postImport(request("req-rows", """
                [
                  {"email": "manual.consent.string@example.com", "consent": "true"},
                  {"full_name": "Без email", "consent": true},
                  {"email": "manual.segments.string@example.com", "consent": true, "segments": "VIP|Москва"},
                  {"email": "manual.date.ru@example.com", "consent": true, "consent_date": "15.09.2026"},
                  {"email": "%s", "consent": true},
                  {"email": "empty.segment@example.com", "consent": true, "segments": ["  "]},
                  {"email": "long.segment@example.com", "consent": true, "segments": ["%s"]},
                  {"email": "no.consent.key@example.com"},
                  {"email": "bad.date@example.com", "consent": true, "consent_date": "2026-02-30"},
                  {"email": "segment.number@example.com", "consent": true, "segments": [1]},
                  {"email": "   ", "consent": true},
                  {"email": "ok@example.com", "consent": true, "consent_date": "2026-09-15", "segments": []}
                ]
                """.formatted(longEmail, longSegment)), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(12))
                .andExpect(jsonPath("$.acceptedRows").value(1))
                .andExpect(jsonPath("$.rejectedRows").value(11))
                .andExpect(jsonPath("$.errors[0].code").value("CONSENT_REQUIRED"))
                .andExpect(jsonPath("$.errors[1].index").value(2))
                .andExpect(jsonPath("$.errors[1].email").doesNotExist())
                .andExpect(jsonPath("$.errors[1].code").value("EMAIL_REQUIRED"))
                .andExpect(jsonPath("$.errors[2].code").value("SEGMENTS_INVALID"))
                .andExpect(jsonPath("$.errors[3].code").value("DATE_INVALID"))
                .andExpect(jsonPath("$.errors[4].code").value("EMAIL_TOO_LONG"))
                .andExpect(jsonPath("$.errors[5].code").value("SEGMENT_NAME_INVALID"))
                .andExpect(jsonPath("$.errors[6].code").value("SEGMENT_NAME_INVALID"))
                .andExpect(jsonPath("$.errors[7].code").value("CONSENT_REQUIRED"))
                .andExpect(jsonPath("$.errors[8].code").value("DATE_INVALID"))
                .andExpect(jsonPath("$.errors[9].code").value("SEGMENTS_INVALID"))
                .andExpect(jsonPath("$.errors[10].code").value("EMAIL_REQUIRED"))
                .andExpect(jsonPath("$.errors[10].email").value("   "));

        assertThat(client("ok@example.com").getConsentAt()).isEqualTo(Instant.parse("2026-09-15T00:00:00Z"));
        assertThat(count("SELECT count(*) FROM clients")).isEqualTo(1);
    }

    @Test
    void rejectedRowDoesNotOccupyEmail() throws Exception {
        postImport(request("req-occupy", """
                [{"email": "same@example.com", "consent": "yes"},
                 {"email": "same@example.com", "consent": true}]
                """), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedRows").value(1))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].index").value(1))
                .andExpect(jsonPath("$.errors[0].code").value("CONSENT_REQUIRED"));

        assertThat(count("SELECT count(*) FROM clients WHERE email = 'same@example.com'")).isEqualTo(1);
    }

    @Test
    void validSampleSetIsAcceptedCompletely() throws Exception {
        postImport(request("req-valid-set", resource("clients.json")), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(66))
                .andExpect(jsonPath("$.acceptedRows").value(66))
                .andExpect(jsonPath("$.rejectedRows").value(0))
                .andExpect(jsonPath("$.errors.length()").value(0));

        assertThat(count("SELECT count(*) FROM clients")).isEqualTo(66);
    }

    @Test
    void segmentMatchedTrimmedCaseInsensitiveWithLowestId() throws Exception {
        Segment lowest = segmentRepository.saveAndFlush(new Segment("VIP", null, adminId));
        Segment other = segmentRepository.saveAndFlush(new Segment("vip", null, adminId));

        postImport(request("req-seg", """
                [{"email": "seg@example.com", "consent": true, "segments": [" vip ", "Vip", "Москва"]},
                 {"email": "seg2@example.com", "consent": true, "segments": ["москва"]}]
                """), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedRows").value(2));

        assertThat(count("SELECT count(*) FROM segment_clients WHERE segment_id = ?", lowest.getId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM segment_clients WHERE segment_id = ?", other.getId())).isZero();
        // «Москва» создана один раз с написанием из первой строки, оба клиента в ней
        assertThat(jdbc.queryForList("SELECT name FROM segments WHERE lower(name) = 'москва'", String.class))
                .containsExactly("Москва");
        assertThat(segmentsOf("seg2@example.com")).containsExactly("Москва");
    }

    @Test
    void existingAndArchivedClientsAreNotUpdated() throws Exception {
        Client archived = new Client("gone@example.com", "Старое имя", false, null);
        archived.setArchived(true);
        clientRepository.saveAndFlush(archived);
        clientRepository.saveAndFlush(new Client("here@example.com", "Старое имя", false, null));

        String body = postImport(request("req-existing", """
                [{"email": "GONE@example.com", "full_name": "Новое имя", "consent": true, "segments": ["X"]},
                 {"email": "here@example.com", "full_name": "Новое имя", "consent": true}]
                """), false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedRows").value(0))
                .andExpect(jsonPath("$.errors[0].code").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.errors[0].email").value("GONE@example.com"))
                .andExpect(jsonPath("$.errors[1].code").value("EMAIL_ALREADY_EXISTS"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(json.readTree(body).get("errors").get(0).get("message").stringValue()).contains("архив");
        assertThat(client("gone@example.com").getFullName()).isEqualTo("Старое имя");
        assertThat(client("here@example.com").isConsentFlag()).isFalse();
        assertThat(count("SELECT count(*) FROM segments")).isZero();
    }

    // ---------- ошибки всего запроса ----------

    @Test
    void requestLevelValidation() throws Exception {
        postImport("""
                {"source": "1C", "clients": [{"email": "a@example.com", "consent": true}]}
                """, false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'requestId')]").exists());

        postImport(request("req-empty", "[]"), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'clients')]").exists());

        postImport(request("req-not-object", "[\"a@example.com\"]"), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        postImport("это не JSON", false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        List<String> many = new ArrayList<>();
        for (int i = 0; i < 10_001; i++) {
            many.add("{\"email\":\"c" + i + "@example.com\",\"consent\":false}");
        }
        postImport(request("req-large", "[" + String.join(",", many) + "]"), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMPORT_TOO_LARGE"));

        assertThat(count("SELECT count(*) FROM import_batches")).isZero();
    }

    @Test
    void importRequiresSessionAndWriteRole() throws Exception {
        String body = request("req-auth", "[{\"email\": \"a@example.com\", \"consent\": true}]");

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post(URL).with(as("ANALYST")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(URL).with(as("MARKETER")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedRows").value(1));
    }

    // ---------- аудит ----------

    @Test
    void importWritesAuditRecordButDryRunAndRepeatDoNot() throws Exception {
        String body = request("req-audit", """
                [{"email": "audit.ok@example.com", "consent": true},
                 {"email": "bad", "consent": true}]
                """);
        String auditSql = "SELECT count(*) FROM audit_log "
                + "WHERE action = 'CLIENTS_IMPORTED' AND entity_type = 'IMPORT_BATCH'";
        int before = count(auditSql);

        // проверка без записи ничего не меняет, значит, и в аудит не пишет
        postImport(body, true).andExpect(status().isOk());
        assertThat(count(auditSql)).isEqualTo(before);

        String report = postImport(body, false)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long batchId = json.readTree(report).get("importBatchId").longValue();

        assertThat(count(auditSql)).isEqualTo(before + 1);
        Map<String, Object> record = jdbc.queryForMap("""
                SELECT user_id, details->>'source' AS source, details->>'total' AS total,
                       details->>'accepted' AS accepted, details->>'rejected' AS rejected
                FROM audit_log WHERE action = 'CLIENTS_IMPORTED' AND entity_id = ?
                """, batchId);
        assertThat(record.get("user_id")).isEqualTo(adminId);
        assertThat(record.get("source")).isEqualTo("1C");
        assertThat(record.get("total")).isEqualTo("2");
        assertThat(record.get("accepted")).isEqualTo("1");
        assertThat(record.get("rejected")).isEqualTo("1");

        // повтор с тем же requestId возвращает прежний отчёт и ничего не меняет, в том числе в аудите
        postImport(body, false).andExpect(status().isOk());
        assertThat(count(auditSql)).isEqualTo(before + 1);
    }
}
