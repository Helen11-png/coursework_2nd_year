package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.mailforge.backend.auth.AppUser;
import com.mailforge.backend.delivery.DeliveryService;

// Те же свойства, что в других API-тестах: контекст и контейнер с базой переиспользуются.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class CampaignFlowTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DeliveryService delivery;

    private Long adminId;
    private Long templateId;
    private Long segmentId;
    private Long consentedA;
    private Long consentedB;
    private Long withoutConsent;

    @BeforeEach
    void setUp() {
        cleanup();
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);

        templateId = jdbc.queryForObject(
                "INSERT INTO templates (name, owner_id, html_body) VALUES ('Тест', ?, '<p>Привет</p>') RETURNING id",
                Long.class, adminId);
        segmentId = jdbc.queryForObject(
                "INSERT INTO segments (name, created_by) VALUES ('Тестовый сегмент', ?) RETURNING id",
                Long.class, adminId);
        consentedA = client("a@example.com", true);
        consentedB = client("b@example.com", true);
        withoutConsent = client("c@example.com", false);
        for (Long id : new Long[] {consentedA, consentedB, withoutConsent}) {
            jdbc.update("INSERT INTO segment_clients (segment_id, client_id) VALUES (?, ?)", segmentId, id);
        }
        setSetting("mock.failure_probability", "0");
        setSetting("retry.delay_seconds", "0");
        setSetting("retry.max_attempts", "3");
    }

    @AfterEach
    void tearDown() {
        cleanup();
        setSetting("mock.failure_probability", "10");
        setSetting("retry.delay_seconds", "30");
        setSetting("retry.max_attempts", "3");
    }

    private void cleanup() {
        // порядок важен из-за внешних ключей; другие тесты тоже чистят свои таблицы
        jdbc.update("DELETE FROM delivery_attempts");
        jdbc.update("DELETE FROM delivery_log");
        jdbc.update("DELETE FROM campaigns");
        jdbc.update("DELETE FROM template_versions");
        jdbc.update("DELETE FROM segment_clients");
        jdbc.update("DELETE FROM segments");
        jdbc.update("DELETE FROM clients");
        jdbc.update("DELETE FROM templates");
    }

    private Long client(String email, boolean consent) {
        return jdbc.queryForObject(
                "INSERT INTO clients (email, full_name, consent_flag) VALUES (?, 'Тест', ?) RETURNING id",
                Long.class, email, consent);
    }

    private void setSetting(String key, String value) {
        jdbc.update("UPDATE settings SET value = ? WHERE key = ?", value, key);
    }

    private RequestPostProcessor as(String role) {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Тест", role, true));
    }

    private Long createCampaign() throws Exception {
        mockMvc.perform(post("/api/campaigns").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateId\": " + templateId + ", \"segmentId\": " + segmentId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.templateVersionNo").value(1));
        return jdbc.queryForObject("SELECT max(id) FROM campaigns", Long.class);
    }

    @Test
    void clientWithoutConsentIsNeverQueuedAndOthersAreDelivered() throws Exception {
        Long campaignId = createCampaign();

        mockMvc.perform(post("/api/campaigns/{id}/launch", campaignId).with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        Integer queued = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_log WHERE campaign_id = ?", Integer.class, campaignId);
        assertThat(queued).isEqualTo(2);
        Integer forNonConsented = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_log WHERE client_id = ?", Integer.class, withoutConsent);
        assertThat(forNonConsented).isZero();

        delivery.processBatch();

        Integer sent = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_log WHERE campaign_id = ? AND status = 'SENT'",
                Integer.class, campaignId);
        assertThat(sent).isEqualTo(2);
        String campaignStatus = jdbc.queryForObject(
                "SELECT status FROM campaigns WHERE id = ?", String.class, campaignId);
        assertThat(campaignStatus).isEqualTo("FINISHED");

        mockMvc.perform(get("/api/delivery-log").param("campaignId", String.valueOf(campaignId)).with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].status").value("SENT"));

        mockMvc.perform(get("/api/reports/campaigns/{id}", campaignId).with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(2))
                .andExpect(jsonPath("$.queuedWithoutConsent").value(0))
                .andExpect(jsonPath("$.skippedWithoutConsent").value(1))
                .andExpect(jsonPath("$.successRate").value(100.0));
    }

    @Test
    void previewShowsFrozenSnapshotEvenAfterTemplateIsEdited() throws Exception {
        Long campaignId = createCampaign();
        jdbc.update("UPDATE templates SET html_body = '<p>Изменено после</p>' WHERE id = ?", templateId);

        mockMvc.perform(get("/api/campaigns/{id}/preview", campaignId).with(as("ANALYST")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templateVersionNo").value(1))
                .andExpect(jsonPath("$.htmlBody").value("<p>Привет</p>"));
        mockMvc.perform(get("/api/campaigns/{id}/preview", 999999).with(as("ANALYST")))
                .andExpect(status().isNotFound());
    }

    @Test
    void secondLaunchIsRejectedAndDoesNotDuplicate() throws Exception {
        Long campaignId = createCampaign();
        mockMvc.perform(post("/api/campaigns/{id}/launch", campaignId).with(as("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/campaigns/{id}/launch", campaignId).with(as("ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAMPAIGN_NOT_SCHEDULED"));

        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_log WHERE campaign_id = ?", Integer.class, campaignId);
        assertThat(rows).isEqualTo(2);
    }

    @Test
    void failedSendsAreRetriedAndThenMarkedFailed() throws Exception {
        setSetting("mock.failure_probability", "100");
        Long campaignId = createCampaign();
        mockMvc.perform(post("/api/campaigns/{id}/launch", campaignId).with(as("ADMIN")))
                .andExpect(status().isOk());

        delivery.processBatch();
        delivery.processBatch();
        delivery.processBatch();

        Integer failed = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_log WHERE campaign_id = ? AND status = 'FAILED' AND attempt_count = 3",
                Integer.class, campaignId);
        assertThat(failed).isEqualTo(2);
        Integer attempts = jdbc.queryForObject("SELECT count(*) FROM delivery_attempts", Integer.class);
        assertThat(attempts).isEqualTo(6);
        String campaignStatus = jdbc.queryForObject(
                "SELECT status FROM campaigns WHERE id = ?", String.class, campaignId);
        assertThat(campaignStatus).isEqualTo("FAILED");
    }

    @Test
    void segmentWithoutConsentedClientsCannotBeUsed() throws Exception {
        jdbc.update("UPDATE clients SET consent_flag = FALSE");

        mockMvc.perform(post("/api/campaigns").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateId\": " + templateId + ", \"segmentId\": " + segmentId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_ELIGIBLE_RECIPIENTS"));
    }

    @Test
    void analystCanReadButCannotCreateCampaign() throws Exception {
        mockMvc.perform(get("/api/campaigns").with(as("ANALYST")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/campaigns").with(as("ANALYST"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"templateId\": " + templateId + ", \"segmentId\": " + segmentId + "}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
