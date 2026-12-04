package ru.kazan.citythanks.moderation.domain.check;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class DatesNotInPastCheckTest {

    private final DatesNotInPastCheck check = new DatesNotInPastCheck();

    @Test
    void passesForFutureCreateDates() {
        CheckResult result = check.run(CheckFixtures.createContext(CheckFixtures.survey()));

        assertPassed(result);
    }

    @Test
    void passesWhenStartIsWithinFiveMinuteTolerance() {
        CheckVersion version = CheckFixtures.survey(
                "Опрос",
                CheckFixtures.NOW.minus(Duration.ofMinutes(4)),
                CheckFixtures.ENDS_AT
        );

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertPassed(result);
    }

    @Test
    void failsWhenStartIsOlderThanToleranceOnCreate() {
        CheckVersion version = CheckFixtures.survey(
                "Опрос",
                CheckFixtures.NOW.minus(Duration.ofMinutes(6)),
                CheckFixtures.ENDS_AT
        );

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "5 минут");
    }

    @Test
    void failsWhenEndsInPast() {
        CheckVersion version = CheckFixtures.survey(
                "Опрос",
                CheckFixtures.NOW.minus(Duration.ofMinutes(2)),
                CheckFixtures.NOW.minus(Duration.ofMinutes(1))
        );

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "в будущем");
    }

    @Test
    void failsWhenEndsBeforeStart() {
        CheckVersion version = CheckFixtures.survey(
                "Опрос",
                CheckFixtures.NOW.plus(Duration.ofDays(2)),
                CheckFixtures.NOW.plus(Duration.ofDays(1))
        );

        CheckResult result = check.run(CheckFixtures.createContext(version));

        assertFailed(result, "позже даты начала");
    }

    @Test
    void passesOnEditWhenStartedEventKeepsStartDate() {
        CheckVersion previous = CheckFixtures.withDates(
                CheckFixtures.survey(), CheckFixtures.NOW.minus(Duration.ofHours(1)), CheckFixtures.ENDS_AT);
        CheckVersion edited = CheckFixtures.withDates(
                CheckFixtures.survey(), previous.startsAt(), CheckFixtures.ENDS_AT);

        CheckResult result = check.run(CheckFixtures.editContext(edited, previous));

        assertPassed(result);
    }

    @Test
    void failsOnEditWhenStartedEventChangesStartDate() {
        CheckVersion previous = CheckFixtures.withDates(
                CheckFixtures.survey(), CheckFixtures.NOW.minus(Duration.ofHours(1)), CheckFixtures.ENDS_AT);
        CheckVersion edited = CheckFixtures.withDates(
                CheckFixtures.survey(), CheckFixtures.NOW.minus(Duration.ofMinutes(30)), CheckFixtures.ENDS_AT);

        CheckResult result = check.run(CheckFixtures.editContext(edited, previous));

        assertFailed(result, "нельзя переносить");
    }

    @Test
    void passesOnEditWhenNotStartedEventKeepsFutureStartDate() {
        CheckVersion previous = CheckFixtures.survey();
        CheckVersion edited = CheckFixtures.withDates(
                CheckFixtures.survey(),
                CheckFixtures.NOW.plus(Duration.ofDays(3)),
                CheckFixtures.NOW.plus(Duration.ofDays(4)));

        CheckResult result = check.run(CheckFixtures.editContext(edited, previous));

        assertPassed(result);
    }

    @Test
    void failsOnEditWhenNewStartDateIsTooFarInPast() {
        CheckVersion previous = CheckFixtures.survey();
        CheckVersion edited = CheckFixtures.withDates(
                CheckFixtures.survey(), CheckFixtures.NOW.minus(Duration.ofMinutes(10)), CheckFixtures.ENDS_AT);

        CheckResult result = check.run(CheckFixtures.editContext(edited, previous));

        assertFailed(result, "5 минут");
    }

    private static void assertPassed(CheckResult result) {
        assertThat(result.code()).isEqualTo(DatesNotInPastCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.PASS);
    }

    private static void assertFailed(CheckResult result, String messagePart) {
        assertThat(result.code()).isEqualTo(DatesNotInPastCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.FAIL);
        assertThat(result.message()).contains(messagePart);
    }
}
