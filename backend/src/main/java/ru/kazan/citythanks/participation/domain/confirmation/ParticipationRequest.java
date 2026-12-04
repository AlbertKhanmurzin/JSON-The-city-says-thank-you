package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.SurveyAnswer;

import java.util.List;

public record ParticipationRequest(
        List<SurveyAnswer> answers,
        String secretWord,
        String token
) {

    public ParticipationRequest {
        answers = answers == null ? List.of() : List.copyOf(answers);
    }

    public static ParticipationRequest survey(List<SurveyAnswer> answers) {
        return new ParticipationRequest(answers, null, null);
    }

    public static ParticipationRequest secretWord(String secretWord) {
        return new ParticipationRequest(List.of(), secretWord, null);
    }

    public static ParticipationRequest qr(String token) {
        return new ParticipationRequest(List.of(), null, token);
    }
}
