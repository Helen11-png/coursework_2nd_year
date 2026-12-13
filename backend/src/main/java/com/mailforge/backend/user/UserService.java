package com.mailforge.backend.user;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mailforge.backend.audit.AuditService;
import com.mailforge.backend.common.ApiException;

/** Управление пользователями и ролями (FR-03). Работает с таблицами users и roles напрямую. */
@Service
public class UserService {

    private static final String ADMIN = "ADMIN";
    private static final Set<String> ROLES = Set.of("MARKETER", "ANALYST", ADMIN);

    private static final String SELECT_USER = """
            SELECT u.id, u.email, u.full_name, r.code AS role, u.is_active, u.created_at
            FROM users u JOIN roles r ON r.id = u.role_id
            """;

    private static final RowMapper<UserItem> MAPPER = (rs, i) -> {
        Timestamp created = rs.getTimestamp("created_at");
        return new UserItem(rs.getLong("id"), rs.getString("email"), rs.getString("full_name"),
                rs.getString("role"), rs.getBoolean("is_active"),
                created == null ? null : created.toInstant());
    };

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(JdbcTemplate jdbc, PasswordEncoder encoder, AuditService audit) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<UserItem> list() {
        return jdbc.query(SELECT_USER + " ORDER BY u.id", MAPPER);
    }

    @Transactional
    public UserItem create(UserRequest request) {
        requireRole(request.role());
        Integer taken = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, request.email());
        if (taken != null && taken > 0) {
            throw emailTaken();
        }
        Long id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO users (email, password_hash, full_name, role_id)
                    VALUES (?, ?, ?, ?) RETURNING id
                    """, Long.class, request.email(), encoder.encode(request.password()),
                    request.fullName(), roleId(request.role()));
        } catch (DataIntegrityViolationException e) {
            throw emailTaken();   // два одинаковых запроса пришли одновременно
        }
        audit.record("USER_CREATED", "USER", id, Map.of("email", request.email(), "role", request.role()));
        return find(id);
    }

    @Transactional
    public UserItem changeRole(Long id, String newRole) {
        requireRole(newRole);
        List<Long> admins = lockActiveAdminIds();
        UserItem user = find(id);
        if (user.role().equals(newRole)) {
            return user;   // ничего не изменилось, в аудит не пишем
        }
        if (user.role().equals(ADMIN) && user.active() && admins.stream().allMatch(id::equals)) {
            throw lastAdmin();
        }
        jdbc.update("UPDATE users SET role_id = ? WHERE id = ?", roleId(newRole), id);
        audit.record("USER_ROLE_CHANGED", "USER", id,
                Map.of("email", user.email(), "from", user.role(), "to", newRole));
        return find(id);
    }

    @Transactional
    public UserItem disable(Long id) {
        List<Long> admins = lockActiveAdminIds();
        UserItem user = find(id);
        if (!user.active()) {
            return user;
        }
        if (user.role().equals(ADMIN) && admins.stream().allMatch(id::equals)) {
            throw lastAdmin();
        }
        jdbc.update("UPDATE users SET is_active = FALSE WHERE id = ?", id);
        audit.record("USER_DEACTIVATED", "USER", id, Map.of("email", user.email()));
        return find(id);
    }

    @Transactional
    public UserItem enable(Long id) {
        UserItem user = find(id);
        if (user.active()) {
            return user;
        }
        // Сбрасываем счётчик неверных паролей и блокировку, иначе человек останется заблокированным.
        jdbc.update("UPDATE users SET is_active = TRUE, failed_attempts = 0, locked_until = NULL WHERE id = ?", id);
        audit.record("USER_ACTIVATED", "USER", id, Map.of("email", user.email()));
        return find(id);
    }

    private void requireRole(String role) {
        if (role == null || !ROLES.contains(role)) {
            throw ApiException.badRequest("INVALID_ROLE", "Допустимые роли: MARKETER, ANALYST, ADMIN");
        }
    }

    /**
     * Блокирует строки всех активных администраторов до конца транзакции и возвращает их id.
     * Если два администратора одновременно снимут роль друг с друга, второй запрос дождётся первого
     * и увидит уже актуальный состав, поэтому система не останется без администратора.
     */
    private List<Long> lockActiveAdminIds() {
        return jdbc.queryForList("""
                SELECT u.id FROM users u JOIN roles r ON r.id = u.role_id
                WHERE r.code = 'ADMIN' AND u.is_active
                ORDER BY u.id
                FOR UPDATE OF u
                """, Long.class);
    }

    private Short roleId(String code) {
        return jdbc.queryForObject("SELECT id FROM roles WHERE code = ?", Short.class, code);
    }

    private UserItem find(Long id) {
        return jdbc.query(SELECT_USER + " WHERE u.id = ?", MAPPER, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Пользователь"));
    }

    private ApiException emailTaken() {
        return ApiException.conflict("EMAIL_TAKEN", "Пользователь с таким email уже есть");
    }

    private ApiException lastAdmin() {
        return ApiException.conflict("LAST_ADMIN",
                "Нельзя снять роль администратора или отключить последнего активного администратора");
    }
}