package com.mailforge.backend.client;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "clients")
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "full_name", length = 200)
    private String fullName;

    @Column(name = "consent_flag", nullable = false)
    private boolean consentFlag;

    @Column(name = "consent_at")
    private Instant consentAt;

    @Column(nullable = false)
    private boolean archived = false;

    /** Пакет импорта, которым клиент попал в систему (null, если создан вручную). */
    @Column(name = "import_batch_id", updatable = false)
    private Long importBatchId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    protected Client() {}   // нужен Hibernate

    public Client(String email, String fullName, boolean consentFlag, Instant consentAt) {
        this.email = email;
        this.fullName = fullName;
        this.consentFlag = consentFlag;
        this.consentAt = consentAt;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public boolean isConsentFlag() { return consentFlag; }
    public void setConsentFlag(boolean consentFlag) { this.consentFlag = consentFlag; }
    public Instant getConsentAt() { return consentAt; }
    public void setConsentAt(Instant consentAt) { this.consentAt = consentAt; }
    public boolean isArchived() { return archived; }
    public void setArchived(boolean archived) { this.archived = archived; }
    public Long getImportBatchId() { return importBatchId; }
    public void setImportBatchId(Long importBatchId) { this.importBatchId = importBatchId; }
    public Instant getCreatedAt() { return createdAt; }
}