package ru.kazan.citythanks.moderation.domain;

import java.time.Instant;
import java.util.List;

/**
 * Данные версии мероприятия, нужные скрипт-проверкам. Не зависит от модуля event.
 */
public record CheckVersion(
        String eventId,
        int version,
        String title,
        String description,
        int points,
        Instant startsAt,
        Instant endsAt,
        VerificationKind verificationType,
        List<CheckSurveyQuestion> surveyQuestions,
        Integer slots,
        String secretWord
) {

    public CheckVersion {
        if (surveyQuestions != null) {
            surveyQuestions = List.copyOf(surveyQuestions);
        }
    }
}
