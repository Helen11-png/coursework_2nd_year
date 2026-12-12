package com.mailforge.backend.report;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Отчёты: сводка, отчёт по кампании и выгрузка журнала в CSV. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public ReportService.SummaryReport summary() {
        return service.summary();
    }

    @GetMapping("/campaigns/{id}")
    public ReportService.CampaignReport campaign(@PathVariable Long id) {
        return service.campaign(id);
    }

    @GetMapping({"/campaigns/{id}/export", "/campaigns/{id}/report.csv"})
    public ResponseEntity<byte[]> export(@PathVariable Long id) {
        byte[] body = service.exportCsv(id).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"campaign-" + id + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }
}
