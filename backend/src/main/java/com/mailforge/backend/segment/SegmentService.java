package com.mailforge.backend.segment;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.client.Client;
import com.mailforge.backend.client.ClientRepository;
import com.mailforge.backend.client.ClientResponse;
import com.mailforge.backend.common.ApiException;
import com.mailforge.backend.common.PageResponse;
import com.mailforge.backend.template.CurrentUserProvider;

@Service
public class SegmentService {

    private static final int MAX_LISTED_IDS = 20;

    private final SegmentRepository segments;
    private final ClientRepository clients;
    private final CurrentUserProvider currentUser;
    private final AuditService audit;

    public SegmentService(SegmentRepository segments, ClientRepository clients,
                          CurrentUserProvider currentUser, AuditService audit) {
        this.segments = segments;
        this.clients = clients;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<SegmentResponse> list() {
        return segments.findAllByOrderByIdAsc().stream().map(SegmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public SegmentResponse get(Long id) {
        return SegmentResponse.from(find(id));
    }

    @Transactional
    public SegmentResponse create(SegmentRequest request) {
        Segment segment = new Segment(request.name(), request.description(), currentUser.currentUserId());
        SegmentResponse created = SegmentResponse.from(segments.saveAndFlush(segment));
        audit.record("SEGMENT_CREATED", "SEGMENT", created.id(), Map.of("name", created.name()));
        return created;
    }

    @Transactional
    public SegmentResponse update(Long id, SegmentRequest request) {
        Segment segment = find(id);
        segment.setName(request.name());
        segment.setDescription(request.description());
        SegmentResponse updated = SegmentResponse.from(segments.saveAndFlush(segment));
        audit.record("SEGMENT_UPDATED", "SEGMENT", updated.id(), Map.of("name", updated.name()));
        return updated;
    }

    @Transactional
    public void delete(Long id) {
        Segment segment = find(id);
        if (segments.isUsedByCampaign(id)) {
            throw inUse();
        }
        String name = segment.getName();
        try {
            segments.delete(segment);   // связи в segment_clients удаляются вместе с сегментом
            segments.flush();
        } catch (DataIntegrityViolationException e) {
            throw inUse();              // кампания могла появиться между проверкой и удалением
        }
        audit.record("SEGMENT_DELETED", "SEGMENT", id, Map.of("name", name));
    }

    @Transactional(readOnly = true)
    public PageResponse<ClientResponse> members(Long id, int page, int size) {
        find(id);   // 404, если сегмента нет
        Pageable pageable = PageResponse.pageable(page, size, Sort.unsorted());
        return PageResponse.from(segments.findMembers(id, pageable).map(ClientResponse::from));
    }

    /** Заменяет состав сегмента целиком. Неверными считаются несуществующие id и клиенты в архиве. */
    @Transactional
    public void replaceMembers(Long id, SegmentMembersRequest request) {
        Segment segment = find(id);
        Set<Long> requested = new LinkedHashSet<>(request.clientIds());
        List<Client> found = clients.findAllById(requested);

        Set<Long> valid = found.stream().filter(c -> !c.isArchived())
                .map(Client::getId).collect(Collectors.toSet());
        List<Long> invalid = requested.stream().filter(cid -> !valid.contains(cid)).toList();
        if (!invalid.isEmpty()) {
            throw ApiException.badRequest("INVALID_CLIENT_IDS", describe(invalid));
        }

        Set<Client> newMembers = new HashSet<>(found);
        segment.getClients().retainAll(newMembers);   // убираем тех, кого в новом списке нет
        segment.getClients().addAll(newMembers);      // добавляем новых
        segments.flush();
        audit.record("SEGMENT_MEMBERS_REPLACED", "SEGMENT", id, Map.of("count", newMembers.size()));
    }

    private String describe(List<Long> invalid) {
        String shown = invalid.stream().limit(MAX_LISTED_IDS).map(String::valueOf)
                .collect(Collectors.joining(", "));
        String rest = invalid.size() > MAX_LISTED_IDS ? " и ещё " + (invalid.size() - MAX_LISTED_IDS) : "";
        return "Клиенты не найдены или в архиве: " + shown + rest;
    }

    private ApiException inUse() {
        return ApiException.conflict("SEGMENT_IN_USE", "Сегмент используется в кампании, удалить его нельзя");
    }

    private Segment find(Long id) {
        return segments.findById(id).orElseThrow(() -> ApiException.notFound("Сегмент"));
    }
}