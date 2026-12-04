package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.SurveyAnswer;
import ru.kazan.citythanks.participation.domain.VerificationKind;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Проверка ответов на закрытый опрос: обязательные вопросы и допустимые варианты.
 */
public class SurveyHandler implements ParticipationHandler {

    private static final String SINGLE_CHOICE = "SINGLE_CHOICE";

    @Override
    public VerificationKind verificationType() {
        return VerificationKind.SURVEY;
    }

    @Override
    public ParticipationConfirmation confirm(ConfirmationContext context, ParticipationRequest request) {
        Map<String, SurveyAnswer> answersByQuestion = new LinkedHashMap<>();
        Set<String> invalidQuestionIds = new LinkedHashSet<>();

        for (SurveyAnswer answer : request.answers()) {
            if (answersByQuestion.putIfAbsent(answer.questionId(), answer) != null) {
                invalidQuestionIds.add(answer.questionId());
            }
        }

        Map<String, ConfirmationContext.Question> questionsById = new LinkedHashMap<>();
        for (ConfirmationContext.Question question : context.questions()) {
            questionsById.put(question.id(), question);
        }

        Set<String> missingQuestionIds = new LinkedHashSet<>();
        for (ConfirmationContext.Question question : context.questions()) {
            SurveyAnswer answer = answersByQuestion.get(question.id());
            if (answer == null || answer.selectedOptionIds().isEmpty()) {
                if (question.required()) {
                    missingQuestionIds.add(question.id());
                }
                continue;
            }
            validateAnswer(question, answer, invalidQuestionIds);
        }

        for (String questionId : answersByQuestion.keySet()) {
            if (!questionsById.containsKey(questionId)) {
                invalidQuestionIds.add(questionId);
            }
        }

        if (!missingQuestionIds.isEmpty() || !invalidQuestionIds.isEmpty()) {
            throw new SurveyValidationException(
                    "Некорректные ответы на опрос",
                    List.copyOf(missingQuestionIds),
                    List.copyOf(invalidQuestionIds)
            );
        }

        List<SurveyAnswer> normalized = new ArrayList<>();
        for (ConfirmationContext.Question question : context.questions()) {
            SurveyAnswer answer = answersByQuestion.get(question.id());
            if (answer != null && !answer.selectedOptionIds().isEmpty()) {
                normalized.add(answer);
            }
        }
        return new ParticipationConfirmation(normalized);
    }

    private static void validateAnswer(
            ConfirmationContext.Question question,
            SurveyAnswer answer,
            Set<String> invalidQuestionIds
    ) {
        Set<String> allowedOptions = new LinkedHashSet<>(question.optionIds());
        for (String optionId : answer.selectedOptionIds()) {
            if (!allowedOptions.contains(optionId)) {
                invalidQuestionIds.add(question.id());
                return;
            }
        }
        if (SINGLE_CHOICE.equals(question.type()) && answer.selectedOptionIds().size() != 1) {
            invalidQuestionIds.add(question.id());
        }
    }
}
