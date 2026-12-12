package com.mailforge.backend.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import java.util.List;

import com.mailforge.backend.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Вход и текущий пользователь. Выход настроен в SecurityConfig (POST /api/auth/logout). */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /** После скольких неверных паролей подряд вход блокируется, и на сколько минут. */
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    private final JdbcTemplate jdbc;

    public AuthController(AuthenticationManager authenticationManager, JdbcTemplate jdbc) {
        this.authenticationManager = authenticationManager;
        this.jdbc = jdbc;
    }

    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest body,
                              HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication;
        List<Boolean> locked = jdbc.queryForList(
                "SELECT locked_until > now() FROM users WHERE lower(email) = lower(?)", Boolean.class, body.email());
        if (!locked.isEmpty() && Boolean.TRUE.equals(locked.get(0))) {
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED",
                    "Вход временно заблокирован из-за неверных паролей. Попробуйте позже");
        }
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(body.email(), body.password()));
        } catch (AuthenticationException e) {
            registerFailure(body.email());
            // неверный пароль, неизвестный email и отключённый пользователь отвечаем одинаково
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Неверный email или пароль");
        }

        jdbc.update("UPDATE users SET failed_attempts = 0, locked_until = NULL WHERE lower(email) = lower(?)",
                body.email());
        if (request.getSession(false) != null) {
            request.changeSessionId();   // защита от подмены сессии
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        return UserResponse.from((AppUser) authentication.getPrincipal());
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AppUser user) {
        return UserResponse.from(user);
    }

    /** Считает неверный пароль; на пятом подряд блокирует вход на 15 минут и обнуляет счётчик. */
    private void registerFailure(String email) {
        jdbc.update("UPDATE users SET failed_attempts = failed_attempts + 1 WHERE lower(email) = lower(?)", email);
        jdbc.update("UPDATE users SET locked_until = now() + make_interval(mins => ?), failed_attempts = 0 "
                + "WHERE lower(email) = lower(?) AND failed_attempts >= ?", LOCK_MINUTES, email, MAX_FAILED_ATTEMPTS);
    }
}
