package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.SurveyAnswer;

import java.util.List;

public record ParticipationConfirmation(
        List<SurveyAnswer> answers
) {

    public ParticipationConfirmation {
        answers = answers == null ? List.of() : List.copyOf(answers);
    }
}
