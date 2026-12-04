package ru.kazan.citythanks.event.domain;

import java.util.List;

public record SurveyQuestion(
        String id,
        String text,
        QuestionType type,
        List<SurveyOption> options,
        boolean required
) {

    public SurveyQuestion {
        requireText(id, "id");
        requireText(text, "text");
        if (type == null) {
            throw new IllegalArgumentException("Вопрос опроса: поле type обязательно");
        }
        if (options == null) {
            throw new IllegalArgumentException("Вопрос опроса: options обязательны");
        }
        options = List.copyOf(options);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Вопрос опроса: поле " + field + " не должно быть пустым");
        }
    }
}
