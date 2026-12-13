package com.mailforge.backend.clientimport;

import java.util.List;

/** Отчёт об импорте. Тот же JSON сохраняется в import_batches.report и отдаётся на повторный запрос. */
public record ClientImportReport(
        Long importBatchId,
        String requestId,
        boolean dryRun,
        int totalRows,
        int acceptedRows,
        int rejectedRows,
        List<RowError> errors) {

    /** Отклонённый клиент: index с единицы, email как пришёл в запросе. */
    public record RowError(int index, String email, String code, String message) {}
}
