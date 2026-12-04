package ru.kazan.citythanks.participation.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * QR-токен мероприятия. Один активный токен на мероприятие; при перегенерации старый отзывается.
 */
public record QrToken(
        String id,
        String eventId,
        String token,
        Instant createdAt,
        Instant revokedAt
) {

    public QrToken {
        requireText(id, "id");
        requireText(eventId, "eventId");
        requireText(token, "token");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    public QrToken revoked(Instant now) {
        return new QrToken(id, eventId, token, createdAt, now);
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
