package com.mailforge.backend;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.auth.AppUser;
import com.mailforge.backend.template.Template;
import com.mailforge.backend.template.TemplateRepository;
import com.mailforge.backend.template.TemplateVersion;
import com.mailforge.backend.template.TemplateVersionRepository;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "ADMIN_LOGIN=tpl-admin@test.local",
        "ADMIN_PASSWORD=Secret-123"
})
@Transactional
class TemplateVersionApiTest {

    private static final String ADMIN_LOGIN = "tpl-admin@test.local";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TemplateRepository templates;

    @Autowired
    private TemplateVersionRepository versions;

    private Long adminId;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, ADMIN_LOGIN);
    }

    private RequestPostProcessor asAdmin() {
        return user(new AppUser(adminId, ADMIN_LOGIN, "n/a", "Администратор", "ADMIN", true));
    }

    private Template templateWithTwoVersions() {
        Template template = templates.saveAndFlush(new Template("Welcome", "<h1>current</h1>", adminId));
        versions.saveAndFlush(new TemplateVersion(template.getId(), 1, "<p>v1</p>", adminId));
        versions.saveAndFlush(new TemplateVersion(template.getId(), 2, "<p>v2</p>", adminId));
        return template;
    }

    @Test
    void listReturnsVersionsNewestFirstWithoutHtmlBody() throws Exception {
        Template template = templateWithTwoVersions();

        mockMvc.perform(get("/api/templates/{id}/versions", template.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].versionNo").value(2))
                .andExpect(jsonPath("$[1].versionNo").value(1))
                .andExpect(jsonPath("$[0].createdBy").value(adminId))
                .andExpect(jsonPath("$[0].htmlBody").doesNotExist());
    }

    @Test
    void listIsEmptyForTemplateWithoutVersions() throws Exception {
        Template template = templates.saveAndFlush(new Template("Empty", "<p>x</p>", adminId));

        mockMvc.perform(get("/api/templates/{id}/versions", template.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void listOfMissingTemplateReturns404() throws Exception {
        mockMvc.perform(get("/api/templates/{id}/versions", 999999).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void getReturnsVersionWithHtmlBody() throws Exception {
        Template template = templateWithTwoVersions();

        mockMvc.perform(get("/api/templates/{id}/versions/{no}", template.getId(), 2).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(2))
                .andExpect(jsonPath("$.htmlBody").value("<p>v2</p>"))
                .andExpect(jsonPath("$.templateId").value(template.getId()));
    }

    @Test
    void getMissingVersionReturns404() throws Exception {
        Template template = templateWithTwoVersions();

        mockMvc.perform(get("/api/templates/{id}/versions/{no}", template.getId(), 99).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void restoreVersionCopiesHtmlBodyIntoTemplate() throws Exception {
        Template template = templateWithTwoVersions();

        mockMvc.perform(post("/api/templates/{id}/versions/{no}/restore", template.getId(), 1).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.htmlBody").value("<p>v1</p>"))
                .andExpect(jsonPath("$.name").value("Welcome"));

        String html = jdbc.queryForObject("SELECT html_body FROM templates WHERE id = ?",
                String.class, template.getId());
        assertThat(html).isEqualTo("<p>v1</p>");
        Integer count = jdbc.queryForObject("SELECT count(*) FROM template_versions WHERE template_id = ?",
                Integer.class, template.getId());
        assertThat(count).isEqualTo(2);   // новая версия не создаётся
    }

    @Test
    void restoreVersionOfArchivedTemplateReturns409() throws Exception {
        Template template = templateWithTwoVersions();
        template.setArchived(true);
        templates.saveAndFlush(template);

        mockMvc.perform(post("/api/templates/{id}/versions/{no}/restore", template.getId(), 1).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TEMPLATE_ARCHIVED"));
    }

    @Test
    void restoreMissingVersionReturns404() throws Exception {
        Template template = templateWithTwoVersions();

        mockMvc.perform(post("/api/templates/{id}/versions/{no}/restore", template.getId(), 99).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}