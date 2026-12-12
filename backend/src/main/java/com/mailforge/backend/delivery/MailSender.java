package com.mailforge.backend.delivery;

/** Отправка письма. Реализации: мок (по умолчанию) и SMTP (Mailtrap), см. свойство mail.provider. */
public interface MailSender {

    SendResult send(String to, String subject, String htmlBody);
}
