package ru.kazan.citythanks.participation.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Предрегистрация жителя на очное мероприятие QR или SECRET_WORD. Уникальна по (eventId, userId).
 */
public record Registration(
        String id,
        String eventId,
        String userId,
        RegistrationStatus status,
        Instant registeredAt,
        Instant cancelledAt,
        Instant checkedInAt
) {

    public Registration {
        requireText(id, "id");
        requireText(eventId, "eventId");
        requireText(userId, "userId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(registeredAt, "registeredAt");
    }

    public static Registration registered(String id, String eventId, String userId, Instant now) {
        return new Registration(id, eventId, userId, RegistrationStatus.REGISTERED, now, null, null);
    }

    public Registration registeredAgain() {
        return new Registration(id, eventId, userId, RegistrationStatus.REGISTERED, registeredAt, null, null);
    }

    public Registration cancelled(Instant now) {
        return new Registration(id, eventId, userId, RegistrationStatus.CANCELLED, registeredAt, now, null);
    }

    public Registration checkedIn(Instant now) {
        return new Registration(id, eventId, userId, RegistrationStatus.CHECKED_IN, registeredAt, null, now);
    }

    public boolean isActive() {
        return status == RegistrationStatus.REGISTERED || status == RegistrationStatus.CHECKED_IN;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
