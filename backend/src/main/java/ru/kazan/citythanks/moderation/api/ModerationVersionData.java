package ru.kazan.citythanks.moderation.api;

import java.time.Instant;
import java.util.List;

public record ModerationVersionData(
        int version,
        String title,
        String description,
        String imageUrl,
        int points,
        Instant startsAt,
        Instant endsAt,
        String verificationType,
        String secretWord,
        Integer slots,
        List<SurveyQuestionData> surveyQuestions
) {

    public ModerationVersionData {
        if (surveyQuestions != null) {
            surveyQuestions = List.copyOf(surveyQuestions);
        }
    }

    public record SurveyQuestionData(
            String id,
            String text,
            String type,
            boolean required,
            List<SurveyOptionData> options
    ) {

        public SurveyQuestionData {
            options = List.copyOf(options);
        }
    }

    public record SurveyOptionData(String id, String text) {
    }
}
