package ru.kazan.citythanks.event.api;

import java.time.Instant;
import java.util.List;

/**
 * Карточка мероприятия для жителя. secretWord сюда не попадает никогда.
 */
public record CatalogEventView(
        String id,
        int version,
        String title,
        String description,
        String imageUrl,
        int points,
        Instant startsAt,
        Instant endsAt,
        String verificationType,
        String badge,
        boolean registrationWindowOpen,
        Integer slotsTotal,
        Integer slotsAvailable,
        boolean registrationOpen,
        boolean participationOpen,
        boolean walkInOpen,
        String myRegistrationStatus,
        String myParticipationStatus,
        List<SurveyQuestionData> surveyQuestions
) {

    public CatalogEventView {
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
