package ru.kazan.citythanks.moderation.domain.check;

import ru.kazan.citythanks.moderation.domain.Check;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckMode;
import ru.kazan.citythanks.moderation.domain.CheckResult;

public final class EventsPerDayLimitCheck implements Check {

    public static final String CODE = "events_per_day_limit";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckResult run(CheckContext context) {
        if (context.mode() != CheckMode.CREATE) {
            return CheckResult.pass(CODE);
        }
        if (context.eventsCreatedInLast24Hours() >= context.maxEventsPerDay()) {
            return CheckResult.fail(CODE,
                    "Превышен лимит создания мероприятий: не более " + context.maxEventsPerDay() + " за 24 часа");
        }
        return CheckResult.pass(CODE);
    }
}
