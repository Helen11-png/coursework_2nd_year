package com.mailforge.backend.delivery;

/** Результат одной попытки отправки письма. */
public record SendResult(boolean ok, String response) {

    public static SendResult ok(String response) {
        return new SendResult(true, response);
    }

    public static SendResult failed(String response) {
        return new SendResult(false, response);
    }
}
