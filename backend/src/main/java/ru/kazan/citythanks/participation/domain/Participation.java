package ru.kazan.citythanks.participation.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Факт участия жителя в мероприятии. Уникален по (eventId, userId).
 */
public record Participation(
        String id,
        String eventId,
        String userId,
        int eventVersion,
        ParticipationStatus status,
        List<SurveyAnswer> answers,
        Instant createdAt
) {

    public Participation {
        requireText(id, "id");
        requireText(eventId, "eventId");
        requireText(userId, "userId");
        if (eventVersion < 1) {
            throw new IllegalArgumentException("eventVersion должна быть не меньше 1");
        }
        Objects.requireNonNull(status, "status");
        answers = answers == null ? List.of() : List.copyOf(answers);
        Objects.requireNonNull(createdAt, "createdAt");
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
