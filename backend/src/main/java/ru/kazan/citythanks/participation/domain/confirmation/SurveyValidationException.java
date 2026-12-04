package ru.kazan.citythanks.participation.domain.confirmation;

import java.util.List;

/**
 * Ошибка валидации ответов на опрос. missingQuestionIds — не заполнены обязательные вопросы,
 * invalidQuestionIds — ответы не соответствуют вопросам или вариантам.
 */
public class SurveyValidationException extends RuntimeException {

    private final List<String> missingQuestionIds;
    private final List<String> invalidQuestionIds;

    public SurveyValidationException(
            String message,
            List<String> missingQuestionIds,
            List<String> invalidQuestionIds
    ) {
        super(message);
        this.missingQuestionIds = List.copyOf(missingQuestionIds);
        this.invalidQuestionIds = List.copyOf(invalidQuestionIds);
    }

    public List<String> missingQuestionIds() {
        return missingQuestionIds;
    }

    public List<String> invalidQuestionIds() {
        return invalidQuestionIds;
    }

    public boolean hasMissingRequiredAnswers() {
        return !missingQuestionIds.isEmpty();
    }
}
