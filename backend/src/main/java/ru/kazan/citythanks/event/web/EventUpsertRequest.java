package ru.kazan.citythanks.event.web;

import ru.kazan.citythanks.event.domain.QuestionType;
import ru.kazan.citythanks.event.domain.VerificationType;

import java.time.Instant;
import java.util.List;

public record EventUpsertRequest(
        String title,
        String description,
        String imageUrl,
        Integer points,
        Instant startsAt,
        Instant endsAt,
        VerificationType verificationType,
        String secretWord,
        Integer slots,
        List<SurveyQuestionRequest> surveyQuestions
) {

    public record SurveyQuestionRequest(
            String id,
            String text,
            QuestionType type,
            Boolean required,
            List<SurveyOptionRequest> options
    ) {
    }

    public record SurveyOptionRequest(String id, String text) {
    }
}
