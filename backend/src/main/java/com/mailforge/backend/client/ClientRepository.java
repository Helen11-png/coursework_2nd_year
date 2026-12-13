package com.mailforge.backend.client;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, Long> {

    Optional<Client> findByEmailIgnoreCase(String email);

    /** Клиенты (в том числе архивные) с любым из email. Email на входе уже в нижнем регистре. */
    @Query("select c from Client c where lower(c.email) in :emails")
    List<Client> findAllByEmailIn(@Param("emails") Collection<String> emails);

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