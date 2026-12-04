package ru.kazan.citythanks.participation.web;

import java.util.List;

public record SurveySubmissionRequest(
        List<AnswerRequest> answers
) {

    public record AnswerRequest(
            String questionId,
            List<String> selectedOptionIds
    ) {
    }
}
