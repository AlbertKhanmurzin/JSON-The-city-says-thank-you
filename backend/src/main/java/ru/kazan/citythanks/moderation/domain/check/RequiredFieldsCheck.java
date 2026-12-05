package ru.kazan.citythanks.moderation.domain.check;

import ru.kazan.citythanks.moderation.domain.Check;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckSurveyQuestion;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.util.ArrayList;
import java.util.List;

public final class RequiredFieldsCheck implements Check {

    public static final String CODE = "required_fields";
    private static final int MAX_SECRET_WORD_LENGTH = 100;

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckResult run(CheckContext context) {
        CheckVersion version = context.version();
        List<String> missing = new ArrayList<>();
        if (isBlank(version.title())) {
            missing.add("title");
        }
        if (isBlank(version.description())) {
            missing.add("description");
        }
        if (version.points() <= 0) {
            missing.add("points");
        }
        if (version.startsAt() == null) {
            missing.add("startsAt");
        }
        if (version.endsAt() == null) {
            missing.add("endsAt");
        }
        if (version.verificationType() == null) {
            missing.add("verificationType");
        }
        if (!missing.isEmpty()) {
            return CheckResult.fail(CODE, "Заполните обязательные поля: " + String.join(", ", missing));
        }

        return switch (version.verificationType()) {
            case SURVEY -> checkSurvey(version);
            case QR -> checkInPersonSlots(version, "QR");
            case SECRET_WORD -> checkSecretWord(version);
        };
    }

    private CheckResult checkSurvey(CheckVersion version) {
        List<CheckSurveyQuestion> questions = version.surveyQuestions();
        if (questions == null || questions.isEmpty()) {
            return CheckResult.fail(CODE, "Для SURVEY нужен хотя бы один вопрос с вариантами ответов");
        }
        for (CheckSurveyQuestion question : questions) {
            if (question == null || question.options() == null || question.options().isEmpty()) {
                return CheckResult.fail(CODE, "У каждого вопроса SURVEY должны быть варианты ответов");
            }
        }
        return CheckResult.pass(CODE);
    }

    private CheckResult checkInPersonSlots(CheckVersion version, String verificationType) {
        if (version.slots() == null || version.slots() < 1) {
            return CheckResult.fail(CODE,
                    "Для " + verificationType + " поле slots должно быть не меньше 1");
        }
        return CheckResult.pass(CODE);
    }

    private CheckResult checkSecretWord(CheckVersion version) {
        String secretWord = version.secretWord();
        if (isBlank(secretWord)) {
            return CheckResult.fail(CODE, "Для SECRET_WORD нужен непустой secretWord");
        }
        if (secretWord.length() > MAX_SECRET_WORD_LENGTH) {
            return CheckResult.fail(CODE,
                    "secretWord не должен превышать " + MAX_SECRET_WORD_LENGTH + " символов");
        }
        return checkInPersonSlots(version, "SECRET_WORD");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
