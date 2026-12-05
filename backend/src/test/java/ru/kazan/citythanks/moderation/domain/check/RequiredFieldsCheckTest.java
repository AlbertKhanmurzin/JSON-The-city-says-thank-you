package ru.kazan.citythanks.moderation.domain.check;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.moderation.domain.CheckSurveyOption;
import ru.kazan.citythanks.moderation.domain.CheckSurveyQuestion;
import ru.kazan.citythanks.moderation.domain.CheckVersion;
import ru.kazan.citythanks.moderation.domain.QuestionKind;
import ru.kazan.citythanks.moderation.domain.VerificationKind;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RequiredFieldsCheckTest {

    private final RequiredFieldsCheck check = new RequiredFieldsCheck();

    @Test
    void passesForValidSurvey() {
        CheckResult result = check.run(CheckFixtures.createContext(CheckFixtures.survey()));

        assertPassed(result);
    }

    @Test
    void failsWhenTitleIsBlank() {
        CheckResult result = check.run(CheckFixtures.createContext(
                CheckFixtures.survey("   ", CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT)));

        assertFailed(result, "title");
    }

    @Test
    void failsWhenSurveyHasNoQuestions() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Опрос", "Описание", 5,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.SURVEY, List.of(), null, null);

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "вопрос");
    }

    @Test
    void failsWhenSurveyQuestionHasNoOptions() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Опрос", "Описание", 5,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.SURVEY,
                List.of(new CheckSurveyQuestion("q1", "Вопрос", QuestionKind.SINGLE_CHOICE, List.of(), true)),
                null, null);

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "варианты");
    }

    @Test
    void passesForValidQr() {
        CheckResult result = check.run(CheckFixtures.createContext(CheckFixtures.qr()));

        assertPassed(result);
    }

    @Test
    void failsWhenQrHasNoSlots() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Субботник", "Описание", 25,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.QR, null, null, null);

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "slots");
    }

    @Test
    void passesForValidSecretWord() {
        CheckResult result = check.run(CheckFixtures.createContext(CheckFixtures.secretWord()));

        assertPassed(result);
    }

    @Test
    void failsWhenSecretWordHasNoSlots() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Викторина", "Описание", 10,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.SECRET_WORD, null, null, "КАЗАНЬ");

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "slots");
    }

    @Test
    void failsWhenSecretWordIsBlank() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Викторина", "Описание", 10,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.SECRET_WORD, null, 10, "  ");

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "secretWord");
    }

    @Test
    void failsWhenSecretWordIsTooLong() {
        CheckVersion version = new CheckVersion(
                "evt-1", 1, "Викторина", "Описание", 10,
                CheckFixtures.STARTS_AT, CheckFixtures.ENDS_AT,
                VerificationKind.SECRET_WORD, null, 10, "С".repeat(101));

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "100");
    }

    private static void assertPassed(CheckResult result) {
        assertThat(result.code()).isEqualTo(RequiredFieldsCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.PASS);
        assertThat(result.message()).isEqualTo("OK");
    }

    private static void assertFailed(CheckResult result, String messagePart) {
        assertThat(result.code()).isEqualTo(RequiredFieldsCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.FAIL);
        assertThat(result.message()).contains(messagePart);
    }
}
