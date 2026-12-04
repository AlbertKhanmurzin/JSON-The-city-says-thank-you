package ru.kazan.citythanks.event.web;

import ru.kazan.citythanks.event.domain.QuestionType;
import ru.kazan.citythanks.event.domain.VerificationType;

import java.time.Instant;
import java.util.List;

public record OrganizerEventResponse(
        String id,
        int currentVersion,
        String status,
        String verdict,
        String decisionSource,
        String organizerComment,
        String denyReason,
        List<CheckFailure> checkFailures,
        List<String> warnings,
        List<String> lockedFields,
        VersionData versionData
) {

    public record CheckFailure(String code, String status, String message) {
    }

    public record VersionData(
            int version,
            String title,
            String description,
            String imageUrl,
            int points,
            Instant startsAt,
            Instant endsAt,
            VerificationType verificationType,
            String secretWord,
            Integer slots,
            List<SurveyQuestionData> surveyQuestions
    ) {
    }

    public record SurveyQuestionData(
            String id,
            String text,
            QuestionType type,
            boolean required,
            List<SurveyOptionData> options
    ) {
    }

    public record SurveyOptionData(String id, String text) {
    }
}
