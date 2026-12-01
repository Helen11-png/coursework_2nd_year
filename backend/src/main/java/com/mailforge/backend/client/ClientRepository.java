package com.mailforge.backend.client;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, Long> {

    Optional<Client> findByEmailIgnoreCase(String email);

    /** Поиск по части email или имени (pattern вида %текст%, в нижнем регистре). */
    @Query("""
            select c from Client c
            where (:includeArchived = true or c.archived = false)
              and (lower(c.email) like :pattern or lower(coalesce(c.fullName, '')) like :pattern)
            """)
    Page<Client> search(@Param("pattern") String pattern,
                        @Param("includeArchived") boolean includeArchived,
                        Pageable pageable);
}