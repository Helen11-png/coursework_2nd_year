package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.mailforge.backend.auth.AppUser;

// Те же свойства, что в остальных API-тестах: Spring переиспользует контекст и контейнер с базой.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class AuditCallsTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Long adminId;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);
    }

    private RequestPostProcessor asAdmin() {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Администратор", "ADMIN", true));
    }

    /** Создаёт объект через API и возвращает его id из ответа. */
    private long create(String url, String json) throws Exception {
        MvcResult result = mockMvc.perform(post(url).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
        return id.longValue();
    }

    private List<String> actions(String entityType, long entityId) {
        return jdbc.queryForList(
                "SELECT action FROM audit_log WHERE entity_type = ? AND entity_id = ? ORDER BY id",
                String.class, entityType, entityId);
    }

    @Test
    void clientChangesAreAuditedOnlyWhenSomethingChanged() throws Exception {
        long id = create("/api/clients", """
                {"email": "audit-flow@example.com", "fullName": "Audit Flow", "consentFlag": true}
                """);

        mockMvc.perform(put("/api/clients/{id}", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "audit-flow@example.com", "fullName": "Audit Flow 2", "consentFlag": false}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/clients/{id}/archive", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(post("/api/clients/{id}/archive", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(put("/api/clients/{id}", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "audit-flow@example.com", "consentFlag": false}
                                """))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/clients/{id}/restore", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(post("/api/clients/{id}/restore", id).with(asAdmin())).andExpect(status().isOk());

        assertThat(actions("CLIENT", id)).containsExactly(
                "CLIENT_CREATED", "CLIENT_UPDATED", "CLIENT_ARCHIVED", "CLIENT_RESTORED");

        Long userId = jdbc.queryForObject(
                "SELECT user_id FROM audit_log WHERE action = 'CLIENT_CREATED' AND entity_id = ?", Long.class, id);
        assertThat(userId).isEqualTo(adminId);
    }

    @Test
    void segmentChangesAreAudited() throws Exception {
        long clientId = create("/api/clients", """
                {"email": "audit-member@example.com", "consentFlag": false}
                """);
        long id = create("/api/segments", """
                {"name": "Audit segment"}
                """);

        mockMvc.perform(put("/api/segments/{id}", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Audit segment 2"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/segments/{id}/clients", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [" + clientId + "]}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/segments/{id}/clients", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [999999]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/segments/{id}", id).with(asAdmin()))
                .andExpect(status().isNoContent());

        assertThat(actions("SEGMENT", id)).containsExactly(
                "SEGMENT_CREATED", "SEGMENT_UPDATED", "SEGMENT_MEMBERS_REPLACED", "SEGMENT_DELETED");
    }

    @Test
    void templateChangesAreAuditedOnlyWhenSomethingChanged() throws Exception {
        long id = create("/api/templates", """
                {"name": "Audit template", "htmlBody": "<p>hi</p>"}
                """);

        mockMvc.perform(put("/api/templates/{id}", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Audit template 2", "htmlBody": "<p>hello</p>"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/templates/{id}/archive", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(post("/api/templates/{id}/archive", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(put("/api/templates/{id}", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Nope", "htmlBody": "<p>no</p>"}
                                """))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/templates/{id}/restore", id).with(asAdmin())).andExpect(status().isOk());
        mockMvc.perform(post("/api/templates/{id}/restore", id).with(asAdmin())).andExpect(status().isOk());

        assertThat(actions("TEMPLATE", id)).containsExactly(
                "TEMPLATE_CREATED", "TEMPLATE_UPDATED", "TEMPLATE_ARCHIVED", "TEMPLATE_RESTORED");
    }
}