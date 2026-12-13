package com.mailforge.backend.clientimport;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

    Optional<ImportBatch> findByRequestId(String requestId);
}
