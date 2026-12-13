package com.mailforge.backend.client;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.domain.JpaSort;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;
import com.mailforge.backend.common.PageResponse;

@Service
public class ClientService {

    private final ClientRepository clients;
    private final AuditService audit;

    public ClientService(ClientRepository clients, AuditService audit) {
        this.clients = clients;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<ClientResponse> list(String q, boolean includeArchived, int page, int size) {
        Pageable pageable = PageResponse.pageable(
                page,
                size,
                JpaSort.unsafe(
                                "FUNCTION('split_part', fullName, ' ', 2)"
                        )
                        .and(Sort.by("fullName"))
                        .and(Sort.by("id"))
        );


        String pattern = (q == null || q.isBlank()) ? "%" : "%" + q.strip().toLowerCase(Locale.ROOT) + "%";

        return PageResponse.from(
                clients.search(pattern, includeArchived, pageable).map(ClientResponse::from)
        );
    }

    @Transactional(readOnly = true)
    public ClientResponse get(Long id) {
        return ClientResponse.from(find(id));
    }

    @Transactional
    public ClientResponse create(ClientRequest request) {
        ensureEmailFree(request.email(), null);

        Instant consentAt = request.consentFlag() ? Instant.now() : null;

        Client client = new Client(
                request.email(),
                request.fullName(),
                request.consentFlag(),
                consentAt
        );

        ClientResponse created = save(client);
        audit.record("CLIENT_CREATED", "CLIENT", created.id(), Map.of("consentFlag", created.consentFlag()));
        return created;
    }

    @Transactional
    public ClientResponse update(Long id, ClientRequest request) {
        Client client = find(id);

        if (client.isArchived()) {
            throw ApiException.conflict(
                    "CLIENT_ARCHIVED",
                    "Архивного клиента нельзя изменять"
            );
        }

        ensureEmailFree(request.email(), client.getId());

        client.setEmail(request.email());
        client.setFullName(request.fullName());

        applyConsent(client, request.consentFlag());

        ClientResponse updated = save(client);
        audit.record("CLIENT_UPDATED", "CLIENT", updated.id(), Map.of("consentFlag", updated.consentFlag()));
        return updated;
    }

    @Transactional
    public ClientResponse archive(Long id) {
        Client client = find(id);
        boolean changed = !client.isArchived();
        client.setArchived(true);

        ClientResponse response = ClientResponse.from(clients.saveAndFlush(client));
        if (changed) {
            audit.record("CLIENT_ARCHIVED", "CLIENT", id, Map.of());
        }
        return response;
    }

    @Transactional
    public ClientResponse restore(Long id) {
        Client client = find(id);
        boolean changed = client.isArchived();
        client.setArchived(false);

        ClientResponse response = ClientResponse.from(clients.saveAndFlush(client));
        if (changed) {
            audit.record("CLIENT_RESTORED", "CLIENT", id, Map.of());
        }
        return response;
    }

    /** Дату согласия ставим только при переходе false -> true, при отзыве очищаем. */
    private void applyConsent(Client client, boolean consentFlag) {
        if (consentFlag && !client.isConsentFlag()) {
            client.setConsentAt(Instant.now());
        }

        if (!consentFlag) {
            client.setConsentAt(null);
        }

        client.setConsentFlag(consentFlag);
    }

    private void ensureEmailFree(String email, Long selfId) {
        clients.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(selfId)) {
                String message = existing.isArchived()
                        ? "Клиент с таким email уже есть в архиве, восстановите его"
                        : "Клиент с таким email уже есть";

                throw ApiException.conflict("EMAIL_TAKEN", message);
            }
        });
    }

    /** Проверка в сервисе не спасает от гонки двух запросов, поэтому ловим ещё и ошибку базы. */
    private ClientResponse save(Client client) {
        try {
            return ClientResponse.from(clients.saveAndFlush(client));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict(
                    "EMAIL_TAKEN",
                    "Клиент с таким email уже есть"
            );
        }
    }

    private Client find(Long id) {
        return clients.findById(id)
                .orElseThrow(() -> ApiException.notFound("Клиент"));
    }
}