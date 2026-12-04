package ru.kazan.citythanks.participation.domain;

import java.util.List;

/**
 * Ответ жителя на один вопрос опроса.
 */
public record SurveyAnswer(
        String questionId,
        List<String> selectedOptionIds
) {

    public SurveyAnswer {
        requireText(questionId, "questionId");
        selectedOptionIds = selectedOptionIds == null ? List.of() : List.copyOf(selectedOptionIds);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
