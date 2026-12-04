package ru.kazan.citythanks.moderation.domain.check;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;

import static org.assertj.core.api.Assertions.assertThat;

class PointsWithinLimitCheckTest {

    private final PointsWithinLimitCheck check = new PointsWithinLimitCheck();

    @Test
    void passesAtUpperLimit() {
        CheckResult result = check.run(CheckFixtures.createContext(
                CheckFixtures.withPoints(CheckFixtures.survey(), 100)));

        assertPassed(result);
    }

    @Test
    void failsAboveUpperLimit() {
        CheckResult result = check.run(CheckFixtures.createContext(
                CheckFixtures.withPoints(CheckFixtures.survey(), 101)));

        assertFailed(result);
    }

    @Test
    void failsForZeroPoints() {
        CheckResult result = check.run(CheckFixtures.createContext(
                CheckFixtures.withPoints(CheckFixtures.survey(), 0)));

        assertFailed(result);
    }

    private static void assertPassed(CheckResult result) {
        assertThat(result.code()).isEqualTo(PointsWithinLimitCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.PASS);
    }

    private static void assertFailed(CheckResult result) {
        assertThat(result.code()).isEqualTo(PointsWithinLimitCheck.CODE);
        assertThat(result.status()).isEqualTo(CheckStatus.FAIL);
        assertThat(result.message()).contains("100");
    }
}
