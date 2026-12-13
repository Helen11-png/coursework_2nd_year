package com.mailforge.backend.clientimport;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;

/** Пакет импорта клиентов (таблица import_batches). */
@Entity
@Table(name = "import_batches")
public class ImportBatch {

    public static final String FORMAT_API = "API";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 8)
    private String format;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "accepted_rows", nullable = false)
    private int acceptedRows;

    @Column(name = "rejected_rows", nullable = false)
    private int rejectedRows;

    @Column(name = "imported_by", nullable = false, updatable = false)
    private Long importedBy;

    @Column(name = "request_id", length = 64, updatable = false)
    private String requestId;

    /** Отчёт в том виде, в каком его вернули клиенту API. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String report;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    protected ImportBatch() {}   // нужен Hibernate

    public ImportBatch(String fileName, String format, int totalRows, Long importedBy, String requestId) {
        this.fileName = fileName;
        this.format = format;
        this.totalRows = totalRows;
        this.importedBy = importedBy;
        this.requestId = requestId;
    }

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public String getFormat() { return format; }
    public int getTotalRows() { return totalRows; }
    public int getAcceptedRows() { return acceptedRows; }
    public int getRejectedRows() { return rejectedRows; }
    public Long getImportedBy() { return importedBy; }
    public String getRequestId() { return requestId; }
    public String getReport() { return report; }
    public Instant getCreatedAt() { return createdAt; }

    /** Итог импорта: счётчики и отчёт пишутся одним вызовом, когда клиенты уже сохранены. */
    public void complete(int acceptedRows, int rejectedRows, String report) {
        this.acceptedRows = acceptedRows;
        this.rejectedRows = rejectedRows;
        this.report = report;
    }
}
