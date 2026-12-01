package com.mailforge.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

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
import com.mailforge.backend.client.Client;
import com.mailforge.backend.client.ClientRepository;
import com.mailforge.backend.segment.Segment;
import com.mailforge.backend.segment.SegmentRepository;

// Те же свойства, что в TemplateApiTest: Spring переиспользует контекст и контейнер с базой.
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
class SegmentApiTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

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

    /** Порядок важен: кампании ссылаются на сегменты и шаблоны. */
    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM campaigns");
        jdbc.update("DELETE FROM segments");
        jdbc.update("DELETE FROM clients");
        jdbc.update("DELETE FROM templates");
    }

    private RequestPostProcessor asAdmin() {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Администратор", "ADMIN", true));
    }

    private Segment saveSegment(String name) {
        return segmentRepository.saveAndFlush(new Segment(name, null, adminId));
    }

    private Client saveClient(String email) {
        return clientRepository.saveAndFlush(new Client(email, null, false, null));
    }

    private Client saveArchivedClient(String email) {
        Client client = saveClient(email);
        client.setArchived(true);
        return clientRepository.saveAndFlush(client);
    }

    private int membersCount(Long segmentId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM segment_clients WHERE segment_id = ?", Integer.class, segmentId);
        return count == null ? 0 : count;
    }

    private void createCampaignFor(Long segmentId) {
        Long templateId = jdbc.queryForObject(
                "INSERT INTO templates (name, owner_id, html_body) VALUES ('t', ?, '<p>x</p>') RETURNING id",
                Long.class, adminId);
        jdbc.update("INSERT INTO campaigns (name, template_id, segment_id, created_by) VALUES ('tmp', ?, ?, ?)",
                templateId, segmentId, adminId);
    }

    // ---------- POST /api/segments ----------

    @Test
    void createTrimsNameAndSetsCreator() throws Exception {
        mockMvc.perform(post("/api/segments").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": " VIP ", "description": "Important"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("VIP"))
                .andExpect(jsonPath("$.description").value("Important"))
                .andExpect(jsonPath("$.createdBy").value(adminId));
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/segments").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields[?(@.field == 'name')]").exists());
    }

    // ---------- GET /api/segments ----------

    @Test
    void listReturnsSegmentsOrderedById() throws Exception {
        Segment first = saveSegment("Zeta");
        Segment second = saveSegment("Alpha");

        mockMvc.perform(get("/api/segments").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(first.getId()))
                .andExpect(jsonPath("$[1].id").value(second.getId()));
    }

    // ---------- GET /api/segments/{id} ----------

    @Test
    void getMissingSegmentReturns404() throws Exception {
        mockMvc.perform(get("/api/segments/{id}", 999999).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---------- PUT /api/segments/{id} ----------

    @Test
    void updateChangesNameAndClearsMissingDescription() throws Exception {
        Segment saved = segmentRepository.saveAndFlush(new Segment("Old", "Old description", adminId));

        mockMvc.perform(put("/api/segments/{id}", saved.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "New"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New"))
                .andExpect(jsonPath("$.description").doesNotExist());
    }

    // ---------- DELETE /api/segments/{id} ----------

    @Test
    void deleteRemovesSegmentAndLinksButKeepsClients() throws Exception {
        Segment segment = saveSegment("VIP");
        Client client = saveClient("member@example.com");
        mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [" + client.getId() + "]}"))
                .andExpect(status().isNoContent());
        assertThat(membersCount(segment.getId())).isEqualTo(1);

        mockMvc.perform(delete("/api/segments/{id}", segment.getId()).with(asAdmin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/segments/{id}", segment.getId()).with(asAdmin()))
                .andExpect(status().isNotFound());
        assertThat(membersCount(segment.getId())).isZero();
        assertThat(clientRepository.findById(client.getId())).isPresent();
    }

    @Test
    void deleteSegmentUsedByCampaignReturns409() throws Exception {
        Segment segment = saveSegment("Busy");
        createCampaignFor(segment.getId());

        mockMvc.perform(delete("/api/segments/{id}", segment.getId()).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEGMENT_IN_USE"));

        mockMvc.perform(get("/api/segments/{id}", segment.getId()).with(asAdmin()))
                .andExpect(status().isOk());
    }

    @Test
    void deleteMissingSegmentReturns404() throws Exception {
        mockMvc.perform(delete("/api/segments/{id}", 999999).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---------- PUT и GET /api/segments/{id}/clients ----------

    @Test
    void replaceMembersReplacesWholeCompositionAndListIsPaged() throws Exception {
        Segment segment = saveSegment("VIP");
        Client c1 = saveClient("c1@example.com");
        Client c2 = saveClient("c2@example.com");
        Client c3 = saveClient("c3@example.com");

        mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [" + c1.getId() + "," + c2.getId() + "," + c3.getId() + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/segments/{id}/clients", segment.getId()).param("size", "2").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(c1.getId()))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        // повторная замена другим составом: прежний пропадает целиком
        mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [" + c3.getId() + "," + c3.getId() + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/segments/{id}/clients", segment.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(c3.getId()));

        // пустой список очищает сегмент
        mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": []}"))
                .andExpect(status().isNoContent());
        assertThat(membersCount(segment.getId())).isZero();
    }

    @Test
    void replaceMembersRejectsMissingAndArchivedClients() throws Exception {
        Segment segment = saveSegment("VIP");
        Client alive = saveClient("alive@example.com");
        Client archived = saveArchivedClient("archived@example.com");

        String body = mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientIds\": [" + alive.getId() + "," + archived.getId() + ",999999]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLIENT_IDS"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("999999").contains(String.valueOf(archived.getId()));
        assertThat(body).doesNotContain("\"" + alive.getId() + "\"");
        // при ошибке состав не меняется
        assertThat(membersCount(segment.getId())).isZero();
    }

    @Test
    void replaceMembersWithoutClientIdsReturnsValidationError() throws Exception {
        Segment segment = saveSegment("VIP");

        mockMvc.perform(put("/api/segments/{id}/clients", segment.getId()).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void membersOfMissingSegmentReturns404AndPagingIsValidated() throws Exception {
        mockMvc.perform(get("/api/segments/{id}/clients", 999999).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        Segment segment = saveSegment("VIP");
        mockMvc.perform(get("/api/segments/{id}/clients", segment.getId()).param("size", "101").with(asAdmin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }
}