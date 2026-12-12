package com.mailforge.backend.kpi;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mailforge.backend.report.ReportService;

/** GET /api/kpi: доля успешных отправок, порог из настроек и «отправок без согласия» (должно быть 0). */
@RestController
@RequestMapping("/api/kpi")
public class KpiController {

    private final ReportService reports;

    public KpiController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping
    public ReportService.SummaryReport kpi() {
        return reports.summary();
    }
}
