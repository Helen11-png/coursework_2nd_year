package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.mailforge.backend.auth.AppUser;

// Те же свойства, что в остальных API-тестах: Spring переиспользует контекст и контейнер с базой.
// @Transactional: каждый тест откатывает свои изменения в базе.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
@Transactional
class UserApiTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";
    private static final String PASSWORD = "Passw0rd!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder encoder;

    private Long adminId;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);
        // Других администраторов (если они есть в базе) на время теста делаем маркетологами:
        // тест «последний администратор» должен знать, что админ один. Транзакция теста откатится.
        jdbc.update("UPDATE users SET role_id = (SELECT id FROM roles WHERE code = 'MARKETER') "
                + "WHERE id <> ? AND role_id = (SELECT id FROM roles WHERE code = 'ADMIN')", adminId);
    }

    private RequestPostProcessor asAdmin() {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Администратор", "ADMIN", true));
    }

    private RequestPostProcessor asMarketer() {
        return user(new AppUser(adminId, "marketer@test.local", "n/a", "Маркетолог", "MARKETER", true));
    }

    private long createUser(String email, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"password\": \"" + PASSWORD
                                + "\", \"fullName\": \"Test User\", \"role\": \"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
        return id.longValue();
    }

    private ResultActions login(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + PASSWORD + "\"}"));
    }

    private String roleOf(long id) {
        return jdbc.queryForObject(
                "SELECT r.code FROM users u JOIN roles r ON r.id = u.role_id WHERE u.id = ?", String.class, id);
    }

    private int auditCount(String action, long entityId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM audit_log WHERE action = ? AND entity_type = 'USER' AND entity_id = ?",
                Integer.class, action, entityId);
        return count == null ? 0 : count;
    }

    // ---------- GET /api/users ----------

    @Test
    void listReturnsUsersWithoutPasswords() throws Exception {
        mockMvc.perform(get("/api/users").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == 'tpl-admin@test.local' && @.role == 'ADMIN' "
                        + "&& @.active == true)]").exists())
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
    }

    @Test
    void nonAdminCannotManageUsers() throws Exception {
        mockMvc.perform(get("/api/users").with(asMarketer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(put("/api/users/{id}/role", adminId).with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"MARKETER\"}"))
                .andExpect(status().isForbidden());

        assertThat(roleOf(adminId)).isEqualTo("ADMIN");
    }

    // ---------- POST /api/users ----------

    @Test
    void createStoresHashedPasswordAndWritesAudit() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \" New.User@Example.com \", \"password\": \"" + PASSWORD
                                + "\", \"fullName\": \"New User\", \"role\": \"MARKETER\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("new.user@example.com"))
                .andExpect(jsonPath("$.role").value("MARKETER"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        long id = ((Number) JsonPath.read(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id")).longValue();

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, id);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, hash)).isTrue();
        assertThat(auditCount("USER_CREATED", id)).isEqualTo(1);
    }

    @Test
    void createDuplicateInOtherCaseReturns409() throws Exception {
        createUser("dup@example.com", "MARKETER");

        mockMvc.perform(post("/api/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"DUP@Example.com\", \"password\": \"" + PASSWORD
                                + "\", \"fullName\": \"Dup\", \"role\": \"MARKETER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void createRejectsInvalidFields() throws Exception {
        mockMvc.perform(post("/api/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "a@b", "password": "short", "fullName": "", "role": "ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fields[?(@.field == 'password')]").exists())
                .andExpect(jsonPath("$.fields[?(@.field == 'fullName')]").exists());
    }

    // ---------- PUT /api/users/{id}/role ----------

    @Test
    void changeRoleSavesRoleAndWritesAudit() throws Exception {
        long id = createUser("role@example.com", "MARKETER");

        mockMvc.perform(put("/api/users/{id}/role", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ANALYST\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ANALYST"));

        assertThat(roleOf(id)).isEqualTo("ANALYST");
        assertThat(auditCount("USER_ROLE_CHANGED", id)).isEqualTo(1);

        // та же роль повторно: ошибки нет, второй записи в аудите нет
        mockMvc.perform(put("/api/users/{id}/role", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ANALYST\"}"))
                .andExpect(status().isOk());
        assertThat(auditCount("USER_ROLE_CHANGED", id)).isEqualTo(1);
    }

    @Test
    void changeRoleRejectsUnknownRoleAndMissingUser() throws Exception {
        long id = createUser("bad.role@example.com", "MARKETER");

        mockMvc.perform(put("/api/users/{id}/role", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"BOSS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROLE"));
        assertThat(roleOf(id)).isEqualTo("MARKETER");

        mockMvc.perform(put("/api/users/{id}/role", 999999).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ANALYST\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---------- последний администратор ----------

    @Test
    void lastAdminCannotRemoveOwnRole() throws Exception {
        mockMvc.perform(put("/api/users/{id}/role", adminId).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"MARKETER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        assertThat(roleOf(adminId)).isEqualTo("ADMIN");
        assertThat(auditCount("USER_ROLE_CHANGED", adminId)).isZero();
    }

    @Test
    void adminCanRemoveOwnRoleWhenAnotherAdminExists() throws Exception {
        long second = createUser("second.admin@example.com", "ADMIN");

        mockMvc.perform(put("/api/users/{id}/role", adminId).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"MARKETER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MARKETER"));

        assertThat(roleOf(adminId)).isEqualTo("MARKETER");
        assertThat(roleOf(second)).isEqualTo("ADMIN");
    }

    @Test
    void lastAdminCannotBeDisabled() throws Exception {
        mockMvc.perform(post("/api/users/{id}/disable", adminId).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        Boolean active = jdbc.queryForObject("SELECT is_active FROM users WHERE id = ?", Boolean.class, adminId);
        assertThat(active).isTrue();
    }

    // ---------- disable / enable ----------

    @Test
    void disabledUserCannotLogInUntilEnabled() throws Exception {
        long id = createUser("login@example.com", "MARKETER");
        login("login@example.com").andExpect(status().isOk());

        mockMvc.perform(post("/api/users/{id}/disable", id).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(post("/api/users/{id}/disable", id).with(asAdmin()))
                .andExpect(status().isOk());
        login("login@example.com")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mockMvc.perform(post("/api/users/{id}/enable", id).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        login("login@example.com").andExpect(status().isOk());

        assertThat(auditCount("USER_DEACTIVATED", id)).isEqualTo(1);
        assertThat(auditCount("USER_ACTIVATED", id)).isEqualTo(1);
    }

    @Test
    void createWithUnknownRoleReturnsInvalidRole() throws Exception {
        mockMvc.perform(post("/api/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"boss@example.com\", \"password\": \"" + PASSWORD
                                + "\", \"fullName\": \"Boss\", \"role\": \"BOSS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROLE"));

        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = ?", Integer.class, "boss@example.com");
        assertThat(count).isZero();
    }

    @Test
    void enableResetsFailedAttemptsAndLock() throws Exception {
        long id = createUser("locked@example.com", "MARKETER");
        jdbc.update("UPDATE users SET failed_attempts = 5, locked_until = now() + interval '15 minutes' "
                + "WHERE id = ?", id);

        mockMvc.perform(post("/api/users/{id}/disable", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(post("/api/users/{id}/enable", id).with(asAdmin())).andExpect(status().isOk());

        Integer attempts = jdbc.queryForObject("SELECT failed_attempts FROM users WHERE id = ?", Integer.class, id);
        Boolean unlocked = jdbc.queryForObject("SELECT locked_until IS NULL FROM users WHERE id = ?", Boolean.class, id);
        assertThat(attempts).isZero();
        assertThat(unlocked).isTrue();
    }

    @Test
    void existingLoginWithoutEmailFormatIsListedAndCanChangeRole() throws Exception {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role_id)
                VALUES ('legacy-login', 'x', 'Legacy', (SELECT id FROM roles WHERE code = 'MARKETER'))
                RETURNING id
                """, Long.class);

        mockMvc.perform(get("/api/users").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == 'legacy-login')]").exists());

        mockMvc.perform(put("/api/users/{id}/role", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ANALYST\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ANALYST"));
    }
}