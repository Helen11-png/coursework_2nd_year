package com.mailforge.backend.delivery;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Имитатор почтового сервиса: письма никуда не уходят, а часть из них «не доставляется».
 * Вероятность сбоя в процентах хранится в settings (ключ mock.failure_probability), её можно менять без перезапуска.
 */
@Component
@ConditionalOnProperty(name = "mail.provider", havingValue = "mock", matchIfMissing = true)
public class MockMailSender implements MailSender {

    private final JdbcTemplate jdbc;

    public MockMailSender(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public SendResult send(String to, String subject, String htmlBody) {
        int probability = failureProbability();
        if (ThreadLocalRandom.current().nextInt(100) < probability) {
            return SendResult.failed("421 Временная ошибка почтового сервиса (мок)");
        }
        return SendResult.ok("250 OK, письмо принято (мок)");
    }

    private int failureProbability() {
        List<String> values = jdbc.queryForList(
                "SELECT value FROM settings WHERE key = 'mock.failure_probability'", String.class);
        if (values.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(values.get(0).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
