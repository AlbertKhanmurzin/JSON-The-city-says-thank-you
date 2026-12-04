package ru.kazan.citythanks.event.domain;

import java.time.Instant;
import java.util.List;

/**
 * Поля, из которых создаётся версия мероприятия (при создании и при правке).
 */
public record EventVersionDraft(
        String title,
        String description,
        String imageUrl,
        Integer points,
        Instant startsAt,
        Instant endsAt,
        VerificationType verificationType,
        List<SurveyQuestion> surveyQuestions,
        Integer slots,
        String secretWord
) {

    public EventVersion toVersion(String eventId, int version, Instant createdAt, String createdBy) {
        if (points == null) {
            throw new IllegalArgumentException("points обязателен");
        }
        return new EventVersion(
                eventId,
                version,
                createdAt,
                createdBy,
                title,
                description,
                imageUrl,
                points,
                startsAt,
                endsAt,
                verificationType,
                surveyQuestions,
                slots,
                secretWord
        );
    }
}
