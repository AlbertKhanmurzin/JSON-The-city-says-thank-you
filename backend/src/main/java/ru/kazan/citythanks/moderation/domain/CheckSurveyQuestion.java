package ru.kazan.citythanks.moderation.domain;

import java.util.List;

public record CheckSurveyQuestion(
        String id,
        String text,
        QuestionKind type,
        List<CheckSurveyOption> options,
        boolean required
) {

    public CheckSurveyQuestion {
        if (options != null) {
            options = List.copyOf(options);
        }
    }
}
