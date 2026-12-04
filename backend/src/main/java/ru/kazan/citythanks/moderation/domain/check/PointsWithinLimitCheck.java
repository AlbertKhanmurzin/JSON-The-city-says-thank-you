package ru.kazan.citythanks.moderation.domain.check;

import ru.kazan.citythanks.moderation.domain.Check;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckResult;

public final class PointsWithinLimitCheck implements Check {

    public static final String CODE = "points_within_limit";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckResult run(CheckContext context) {
        int points = context.version().points();
        int maxPoints = context.maxPointsPerEvent();
        if (points <= 0 || points > maxPoints) {
            return CheckResult.fail(CODE,
                    "Баллы за мероприятие должны быть больше 0 и не больше " + maxPoints);
        }
        return CheckResult.pass(CODE);
    }
}
