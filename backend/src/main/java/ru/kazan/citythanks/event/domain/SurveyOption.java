package ru.kazan.citythanks.event.domain;

public record SurveyOption(String id, String text) {

    public SurveyOption {
        requireText(id, "id");
        requireText(text, "text");
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Вариант ответа: поле " + field + " не должно быть пустым");
        }
    }
}
