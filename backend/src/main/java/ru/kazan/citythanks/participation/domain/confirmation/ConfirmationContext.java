package ru.kazan.citythanks.participation.domain.confirmation;

import java.util.List;

/**
 * Данные текущей версии мероприятия, нужные стратегии подтверждения участия.
 * secretWord передаётся только обработчику SECRET_WORD и никогда не попадает в публичные ответы.
 */
public record ConfirmationContext(
        String eventId,
        int eventVersion,
        List<Question> questions,
        String secretWord
) {

    public ConfirmationContext {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }

    public record Question(
            String id,
            String type,
            boolean required,
            List<String> optionIds
    ) {

        public Question {
            optionIds = List.copyOf(optionIds);
        }
    }
}
