package com.mailforge.backend.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Демонстрационные данные (синтетические, только профиль dev): 30 клиентов, 4 сегмента, 2 шаблона
 * и два демонстрационных пользователя (маркетолог и аналитик) для показа ролей.
 * Повторный запуск ничего не дублирует. Запускается после AdminSeeder (см. @Order).
 */
@Component
@Profile("dev")
@Order(2)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    /** Пароль демонстрационных пользователей (только для разработки и демонстрации). */
    static final String DEMO_PASSWORD = "Demo12345";

    /** email, имя, согласие (1/0), теги: R постоянный, V VIP, N новый. */
    private static final String[][] CLIENTS = {
            {"anna.ivanova@example.com", "Анна Иванова", "1", "RV"},
            {"petr.sidorov@example.com", "Пётр Сидоров", "1", "R"},
            {"maria.kuznetsova@example.com", "Мария Кузнецова", "1", "RV"},
            {"dmitry.smirnov@example.com", "Дмитрий Смирнов", "1", "R"},
            {"elena.popova@example.com", "Елена Попова", "1", "R"},
            {"sergey.volkov@example.com", "Сергей Волков", "1", "RV"},
            {"olga.sokolova@example.com", "Ольга Соколова", "1", "R"},
            {"ivan.lebedev@example.com", "Иван Лебедев", "1", "R"},
            {"natalia.kozlova@example.com", "Наталья Козлова", "1", "RV"},
            {"alexey.novikov@example.com", "Алексей Новиков", "1", "R"},
            {"tatiana.morozova@example.com", "Татьяна Морозова", "1", "R"},
            {"andrey.petrov@example.com", "Андрей Петров", "1", "RV"},
            {"yulia.orlova@example.com", "Юлия Орлова", "1", "N"},
            {"mikhail.egorov@example.com", "Михаил Егоров", "1", "N"},
            {"kristina.pavlova@example.com", "Кристина Павлова", "1", "N"},
            {"nikita.zaitsev@example.com", "Никита Зайцев", "1", "N"},
            {"daria.belova@example.com", "Дарья Белова", "1", "N"},
            {"egor.fedorov@example.com", "Егор Фёдоров", "1", "N"},
            {"polina.mikhailova@example.com", "Полина Михайлова", "1", "N"},
            {"artem.vasiliev@example.com", "Артём Васильев", "1", "N"},
            // без согласия: в сегментах состоят, но писем не получают
            {"viktoria.nikitina@example.com", "Виктория Никитина", "0", "N"},
            {"maxim.zakharov@example.com", "Максим Захаров", "0", "N"},
            {"irina.golubeva@example.com", "Ирина Голубева", "0", "R"},
            {"oleg.tarasov@example.com", "Олег Тарасов", "0", "R"},
            {"svetlana.kiseleva@example.com", "Светлана Киселёва", "1", ""},
            {"pavel.romanov@example.com", "Павел Романов", "1", ""},
            {"ekaterina.grigorieva@example.com", "Екатерина Григорьева", "1", ""},
            {"denis.belyaev@example.com", "Денис Беляев", "1", ""},
            {"larisa.medvedeva@example.com", "Лариса Медведева", "1", ""},
            {"vladimir.antonov@example.com", "Владимир Антонов", "1", ""},
    };

    private static final String WELCOME_HTML = """
            <div style="font-family:Arial,sans-serif;max-width:560px;margin:0 auto;border:1px solid #e5e5e5">
              <div style="background:#1f2937;color:#fff;padding:24px;font-size:22px">MailForge</div>
              <div style="padding:24px;color:#111827">
                <h2 style="margin-top:0">Добро пожаловать!</h2>
                <p>Спасибо, что с нами. Мы будем рассказывать о новинках и специальных предложениях.</p>
                <a href="https://example.com" style="display:inline-block;background:#2563eb;color:#fff;padding:12px 20px;text-decoration:none">Перейти на сайт</a>
              </div>
            </div>
            """;

    private static final String PROMO_HTML = """
            <div style="font-family:Arial,sans-serif;max-width:560px;margin:0 auto;border:1px solid #e5e5e5">
              <div style="background:#b91c1c;color:#fff;padding:24px;font-size:22px">Скидки выходного дня</div>
              <div style="padding:24px;color:#111827">
                <h2 style="margin-top:0">-20% на всё до воскресенья</h2>
                <p>Только для наших подписчиков. Успейте воспользоваться предложением.</p>
                <a href="https://example.com/sale" style="display:inline-block;background:#111827;color:#fff;padding:12px 20px;text-decoration:none">Смотреть предложения</a>
              </div>
            </div>
            """;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final String adminLogin;

    public DemoDataSeeder(JdbcTemplate jdbc, PasswordEncoder encoder,
                          @Value("${ADMIN_LOGIN:admin}") String adminLogin) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.adminLogin = adminLogin;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Long> admins = jdbc.queryForList(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, adminLogin);
        if (admins.isEmpty()) {
            log.warn("Демо-данные не созданы: администратор '{}' не найден", adminLogin);
            return;
        }
        long adminId = admins.get(0);

        seedUsers();
        seedTemplates(adminId);
        seedClientsAndSegments(adminId);
    }

    private void seedUsers() {
        String hash = encoder.encode(DEMO_PASSWORD);
        addUser("marketer@mailforge.local", "Демо-маркетолог", "MARKETER", hash);
        addUser("analyst@mailforge.local", "Демо-аналитик", "ANALYST", hash);
    }

    private void addUser(String email, String fullName, String role, String hash) {
        jdbc.update("INSERT INTO users (email, password_hash, full_name, role_id) "
                + "SELECT CAST(? AS VARCHAR), CAST(? AS VARCHAR), CAST(? AS VARCHAR), r.id "
                + "FROM roles r WHERE r.code = ? ON CONFLICT (email) DO NOTHING", email, hash, fullName, role);
    }

    private void seedTemplates(long adminId) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM templates", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        jdbc.update("INSERT INTO templates (name, owner_id, html_body) VALUES (?, ?, ?)",
                "Приветственное письмо", adminId, WELCOME_HTML);
        jdbc.update("INSERT INTO templates (name, owner_id, html_body) VALUES (?, ?, ?)",
                "Скидки выходного дня", adminId, PROMO_HTML);
        log.info("Созданы демонстрационные шаблоны");
    }

    private void seedClientsAndSegments(long adminId) {
        Integer exists = jdbc.queryForObject(
                "SELECT count(*) FROM segments WHERE name = 'Все подписчики'", Integer.class);
        if (exists != null && exists > 0) {
            return;
        }

        Map<String, List<Long>> tagged = new LinkedHashMap<>();
        tagged.put("A", new java.util.ArrayList<>());
        tagged.put("N", new java.util.ArrayList<>());
        tagged.put("R", new java.util.ArrayList<>());
        tagged.put("V", new java.util.ArrayList<>());

        for (String[] row : CLIENTS) {
            boolean consent = "1".equals(row[2]);
            jdbc.update("INSERT INTO clients (email, full_name, consent_flag, consent_at) "
                    + "VALUES (?, ?, ?, CASE WHEN ? THEN now() - INTERVAL '14 days' END) "
                    + "ON CONFLICT DO NOTHING", row[0], row[1], consent, consent);
            Long id = jdbc.queryForObject(
                    "SELECT id FROM clients WHERE lower(email) = lower(?)", Long.class, row[0]);
            tagged.get("A").add(id);
            for (String tag : new String[] {"N", "R", "V"}) {
                if (row[3].contains(tag)) {
                    tagged.get(tag).add(id);
                }
            }
        }

        createSegment("Все подписчики", "Все клиенты базы, включая тех, у кого нет согласия", tagged.get("A"), adminId);
        createSegment("Новые клиенты", "Недавно пришедшие клиенты", tagged.get("N"), adminId);
        createSegment("Постоянные клиенты", "Клиенты с регулярными покупками", tagged.get("R"), adminId);
        createSegment("VIP-клиенты", "Самые ценные клиенты", tagged.get("V"), adminId);
        log.info("Созданы демонстрационные клиенты ({}) и сегменты (4)", CLIENTS.length);
    }

    private void createSegment(String name, String description, List<Long> clientIds, long adminId) {
        Long segmentId = jdbc.queryForObject(
                "INSERT INTO segments (name, description, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, description, adminId);
        for (Long clientId : clientIds) {
            jdbc.update("INSERT INTO segment_clients (segment_id, client_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    segmentId, clientId);
        }
    }
}
