package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.auth.AppUser;

/** Аудит (FR-18), настройки (FR-20), KPI (FR-16), блокировка входа (FR-21). */
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class AuditKpiSettingsTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuditService audit;

    private Long adminId;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);
        reset();
    }

    @AfterEach
    void tearDown() {
        reset();
    }

    private void reset() {
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("UPDATE users SET failed_attempts = 0, locked_until = NULL");
        jdbc.update("UPDATE settings SET value = '10' WHERE key = 'mock.failure_probability'");
    }

    private RequestPostProcessor as(String role) {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Тест", role, true));
    }

    @Test
    void auditRecordIsListedForAdminWithEscapedDetails() throws Exception {
        audit.record("CLIENT_CREATED", "CLIENT", 42L, Map.of("name", "Иван \"Тест\"\nвторая строка", "count", 3));

        mockMvc.perform(get("/api/audit").param("entityType", "CLIENT").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].action").value("CLIENT_CREATED"))
                .andExpect(jsonPath("$.items[0].entityId").value(42));
    }

    @Test
    void auditIsForbiddenForMarketer() throws Exception {
        mockMvc.perform(get("/api/audit").with(as("MARKETER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void auditRejectsBadPageSize() throws Exception {
        mockMvc.perform(get("/api/audit").param("size", "0").with(as("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }

    @Test
    void adminReadsAndChangesSettingsAndChangeIsAudited() throws Exception {
        mockMvc.perform(get("/api/settings").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(put("/api/settings/mock.failure_probability").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"25\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("25"));

        String stored = jdbc.queryForObject(
                "SELECT value FROM settings WHERE key = 'mock.failure_probability'", String.class);
        assertThat(stored).isEqualTo("25");
        Integer audited = jdbc.queryForObject(
                "SELECT count(*) FROM audit_log WHERE action = 'SETTING_CHANGED'", Integer.class);
        assertThat(audited).isEqualTo(1);
    }

    @Test
    void settingsRejectBadValuesUnknownKeysAndNonAdmins() throws Exception {
        mockMvc.perform(put("/api/settings/mock.failure_probability").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"101\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SETTING_VALUE"));
        mockMvc.perform(put("/api/settings/mock.failure_probability").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SETTING_VALUE"));
        mockMvc.perform(put("/api/settings/no.such.key").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"1\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SETTING_NOT_FOUND"));
        mockMvc.perform(get("/api/settings").with(as("MARKETER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/settings/retry.max_attempts").with(as("ANALYST"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\": \"2\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void kpiIsReadableByAnalyst() throws Exception {
        mockMvc.perform(get("/api/kpi").with(as("ANALYST")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kpiThreshold").value(99))
                .andExpect(jsonPath("$.queuedWithoutConsent").value(0));
    }

    @Test
    void loginIsLockedAfterFiveWrongPasswordsAndGoodLoginResetsCounter() throws Exception {
        String bad = "{\"email\": \"" + ADMIN_LOGIN + "\", \"password\": \"wrong\"}";
        String good = "{\"email\": \"" + ADMIN_LOGIN + "\", \"password\": \"Secret-123\"}";

        // четыре ошибки, затем верный пароль: счётчик обнуляется
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(good))
                .andExpect(status().isOk());

        // пять ошибок подряд: блокировка, даже верный пароль не пускает
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(good))
                .andExpect(status().is(423))
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }
}
