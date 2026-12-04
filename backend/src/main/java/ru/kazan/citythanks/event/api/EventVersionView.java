package ru.kazan.citythanks.event.api;

import java.time.Instant;
import java.util.List;

public record EventVersionView(
        String eventId,
        int version,
        Instant createdAt,
        String createdBy,
        String title,
        String description,
        String imageUrl,
        int points,
        Instant startsAt,
        Instant endsAt,
        String verificationType,
        List<SurveyQuestionView> surveyQuestions,
        Integer slots,
        String secretWord
) {

    public EventVersionView {
        if (surveyQuestions != null) {
            surveyQuestions = List.copyOf(surveyQuestions);
        }
    }

    public record SurveyQuestionView(
            String id,
            String text,
            String type,
            List<SurveyOptionView> options,
            boolean required
    ) {

        public SurveyQuestionView {
            options = List.copyOf(options);
        }
    }

    public record SurveyOptionView(String id, String text) {
    }
}
