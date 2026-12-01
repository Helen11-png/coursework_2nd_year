package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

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
import com.mailforge.backend.client.Client;
import com.mailforge.backend.client.ClientRepository;

// Те же свойства, что в TemplateApiTest: Spring переиспользует контекст и контейнер с базой.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class ClientApiTest {

    private static final Instant PAST = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ClientRepository repository;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM clients");
    }

    private RequestPostProcessor asMarketer() {
        return user(new AppUser(1L, "marketer@test.local", "n/a", "Маркетолог", "MARKETER", true));
    }

    private Client save(String email, String name, boolean consent) {
        return repository.saveAndFlush(new Client(email, name, consent, consent ? PAST : null));
    }

    private Client saveArchived(String email) {
        Client client = save(email, null, false);
        client.setArchived(true);
        return repository.saveAndFlush(client);
    }

    // ---------- POST /api/clients ----------

    @Test
    void createNormalizesFieldsAndSetsConsentDate() throws Exception {
        mockMvc.perform(post("/api/clients").with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": " Ivan@Mail.RU ", "fullName": " Ivan Petrov ", "consentFlag": true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ivan@mail.ru"))
                .andExpect(jsonPath("$.fullName").value("Ivan Petrov"))
                .andExpect(jsonPath("$.consentFlag").value(true))
                .andExpect(jsonPath("$.archived").value(false));

        Boolean hasDate = jdbc.queryForObject(
                "SELECT consent_at IS NOT NULL FROM clients WHERE email = ?", Boolean.class, "ivan@mail.ru");
        assertThat(hasDate).isTrue();
    }

    @Test
    void createRejectsEmailWithoutDotInDomain() throws Exception {
        mockMvc.perform(post("/api/clients").with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "a@b", "consentFlag": true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'email')]").exists());
    }

    @Test
    void createRejectsBlankEmailAndMissingConsent() throws Exception {
        mockMvc.perform(post("/api/clients").with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fields[?(@.field == 'consentFlag')]").exists());
    }

    @Test
    void createDuplicateInOtherCaseReturns409() throws Exception {
        save("case.test@example.com", null, false);

        mockMvc.perform(post("/api/clients").with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "CASE.Test@Example.com", "consentFlag": false}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void createWithArchivedClientEmailSuggestsRestore() throws Exception {
        saveArchived("gone@example.com");

        String body = mockMvc.perform(post("/api/clients").with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "gone@example.com", "consentFlag": false}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("архив");
    }

    // ---------- GET /api/clients ----------

    @Test
    void listPaginatesAndSearchesByEmailAndName() throws Exception {
        save("a1@example.com", "Alpha", false);
        save("b1@example.com", "Beta", false);
        save("c1@example.com", null, false);

        mockMvc.perform(get("/api/clients").param("size", "2").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/clients").param("page", "1").param("size", "2").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));

        mockMvc.perform(get("/api/clients").param("q", "BETA").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].email").value("b1@example.com"));

        mockMvc.perform(get("/api/clients").param("q", "c1@").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void listRejectsOutOfRangePaging() throws Exception {
        mockMvc.perform(get("/api/clients").param("page", "-1").with(asMarketer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/clients").param("size", "0").with(asMarketer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/clients").param("size", "101").with(asMarketer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }

    // ---------- GET /api/clients/{id} ----------

    @Test
    void getMissingClientReturns404() throws Exception {
        mockMvc.perform(get("/api/clients/{id}", 999999).with(asMarketer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---------- PUT /api/clients/{id} ----------

    @Test
    void updateKeepsConsentDateWhileConsentStays() throws Exception {
        Client saved = save("keep@example.com", "Old name", true);

        mockMvc.perform(put("/api/clients/{id}", saved.getId()).with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "keep@example.com", "fullName": "New name", "consentFlag": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("New name"));

        Client reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getConsentAt()).isEqualTo(PAST);
    }

    @Test
    void updateWithoutConsentClearsConsentDate() throws Exception {
        Client saved = save("revoke@example.com", "Name", true);

        mockMvc.perform(put("/api/clients/{id}", saved.getId()).with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "revoke@example.com", "fullName": "Name", "consentFlag": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consentFlag").value(false));

        Client reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getConsentAt()).isNull();
    }

    @Test
    void updateToAnotherClientsEmailReturns409() throws Exception {
        Client first = save("first@example.com", null, false);
        save("second@example.com", null, false);

        mockMvc.perform(put("/api/clients/{id}", first.getId()).with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "Second@Example.com", "consentFlag": false}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void updateArchivedClientReturns409() throws Exception {
        Client archived = saveArchived("old@example.com");

        mockMvc.perform(put("/api/clients/{id}", archived.getId()).with(asMarketer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "old@example.com", "consentFlag": false}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CLIENT_ARCHIVED"));
    }

    // ---------- archive / restore ----------

    @Test
    void archiveHidesClientFromDefaultListAndIsIdempotent() throws Exception {
        Client saved = save("arch@example.com", null, false);

        mockMvc.perform(post("/api/clients/{id}/archive", saved.getId()).with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));
        mockMvc.perform(post("/api/clients/{id}/archive", saved.getId()).with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        mockMvc.perform(get("/api/clients").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/clients").param("includeArchived", "true").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void restoreReturnsClientToListAndIsIdempotent() throws Exception {
        Client archived = saveArchived("back@example.com");

        mockMvc.perform(post("/api/clients/{id}/restore", archived.getId()).with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));
        mockMvc.perform(post("/api/clients/{id}/restore", archived.getId()).with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));

        mockMvc.perform(get("/api/clients").with(asMarketer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}