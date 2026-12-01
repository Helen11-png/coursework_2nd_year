package com.mailforge.backend.segment;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mailforge.backend.client.Client;

public interface SegmentRepository extends JpaRepository<Segment, Long> {

    List<Segment> findAllByOrderByIdAsc();

    /** Состав сегмента страницами. Сортировка прописана в самом запросе: по id клиента. */
    @Query(value = "select c from Segment s join s.clients c where s.id = :segmentId order by c.id",
            countQuery = "select count(c) from Segment s join s.clients c where s.id = :segmentId")
    Page<Client> findMembers(@Param("segmentId") Long segmentId, Pageable pageable);

    /** Есть ли кампания с этим сегментом (сущности кампании пока нет, поэтому обычный SQL). */
    @Query(value = "select exists (select 1 from campaigns where segment_id = :segmentId)", nativeQuery = true)
    boolean isUsedByCampaign(@Param("segmentId") Long segmentId);
}