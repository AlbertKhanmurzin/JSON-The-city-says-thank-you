package ru.kazan.citythanks.moderation.domain.check;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NoDuplicateCheckTest {

    private final NoDuplicateCheck check = new NoDuplicateCheck();

    @Test
    void failsForSameNormalizedTitleAndDates() {
        CheckVersion target = CheckFixtures.withTitle(
                CheckFixtures.survey(), "Субботник в парке Горького");
        CheckVersion existing = CheckFixtures.withEventId(CheckFixtures.withTitle(
                CheckFixtures.survey(), "  СУББОТНИК   в парке Горького! "), "evt-2");

        CheckResult result = check.run(CheckFixtures.createContext(target, List.of(existing), 1));

        assertFailed(result);
    }

    @Test
    void passesForSameTitleButDifferentDates() {
        CheckVersion target = CheckFixtures.withTitle(
                CheckFixtures.survey(), "Субботник в парке Горького");
        CheckVersion existing = CheckFixtures.withEventId(CheckFixtures.withDates(
                CheckFixtures.withTitle(CheckFixtures.survey(), "Субботник в парке Горького"),
                CheckFixtures.STARTS_AT.plus(Duration.ofDays(1)),
                CheckFixtures.ENDS_AT.plus(Duration.ofDays(1))), "evt-2");

        CheckResult result = check.run(CheckFixtures.createContext(target, List.of(existing), 1));

        assertPassed(result);
    }

    @Test
    void passesForDifferentTitleAndSameDates() {
        CheckVersion target = CheckFixtures.withTitle(CheckFixtures.survey(), "Опрос о сквере");
        CheckVersion existing = CheckFixtures.withEventId(
                CheckFixtures.withTitle(CheckFixtures.survey(), "Субботник"), "evt-2");

        CheckResult result = check.run(CheckFixtures.createContext(target, List.of(existing), 1));

        assertPassed(result);
    }

    @Test
    void ignoresTargetEventItself() {
        CheckVersion target = CheckFixtures.survey();

        CheckResult result = check.run(CheckFixtures.createContext(target, List.of(target), 1));

        assertPassed(result);
    }

    @Test
    void passesWhenTitleOrDatesAreMissing() {
        CheckVersion target = CheckFixtures.withTitle(CheckFixtures.survey(), " ");

        CheckResult result = check.run(CheckFixtures.createContext(target, List.of(), 0));

        assertPassed(result);
    }

    private static void assertPassed(CheckResult result) {
        assertThat(result.code()).isEqualTo(NoDuplicateCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.PASS);
    }

    private static void assertFailed(CheckResult result) {
        assertThat(result.code()).isEqualTo(NoDuplicateCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.FAIL);
        assertThat(result.message()).contains("уже существует");
    }
}
