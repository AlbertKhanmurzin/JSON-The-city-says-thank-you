package ru.kazan.citythanks.moderation.domain.check;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckMode;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EventsPerDayLimitCheckTest {

    private final EventsPerDayLimitCheck check = new EventsPerDayLimitCheck();

    @Test
    void passesWhenBelowDailyLimit() {
        CheckContext context = CheckFixtures.createContext(CheckFixtures.survey(), List.of(), 9);

        CheckResult result = check.run(context);

        assertPassed(result);
    }

    @Test
    void failsWhenDailyLimitReached() {
        CheckContext context = CheckFixtures.createContext(CheckFixtures.survey(), List.of(), 10);

        CheckResult result = check.run(context);

        assertFailed(result);
    }

    @Test
    void doesNotApplyToEdits() {
        CheckVersion previous = CheckFixtures.survey();
        CheckContext context = new CheckContext(
                CheckMode.EDIT,
                CheckFixtures.NOW,
                previous,
                previous,
                List.of(previous),
                50,
                100,
                10
        );

        CheckResult result = check.run(context);

        assertPassed(result);
    }

    private static void assertPassed(CheckResult result) {
        assertThat(result.code()).isEqualTo(EventsPerDayLimitCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.PASS);
    }

    private static void assertFailed(CheckResult result) {
        assertThat(result.code()).isEqualTo(EventsPerDayLimitCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.FAIL);
        assertThat(result.message()).contains("10");
    }
}
