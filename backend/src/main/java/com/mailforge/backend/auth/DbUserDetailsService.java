package com.mailforge.backend.auth;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Загружает пользователя для проверки пароля из таблиц users и roles. */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private static final String SQL = """
            SELECT u.id, u.email, u.password_hash, u.full_name, u.is_active, r.code AS role
            FROM users u JOIN roles r ON r.id = u.role_id
            WHERE lower(u.email) = lower(?)
            """;

    private final JdbcTemplate jdbc;

    public DbUserDetailsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        List<AppUser> found = jdbc.query(SQL,
                (rs, i) -> new AppUser(
                        rs.getLong("id"),
                        rs.getString("email"),
                        rs.getString("password_hash"),
                        rs.getString("full_name"),
                        rs.getString("role"),
                        rs.getBoolean("is_active")),
                email);
        return found.stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден"));
    }
}