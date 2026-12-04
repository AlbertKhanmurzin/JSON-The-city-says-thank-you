package ru.kazan.citythanks.moderation.domain.check;

import ru.kazan.citythanks.moderation.domain.Check;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckMode;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.time.Duration;
import java.time.Instant;

public final class DatesNotInPastCheck implements Check {

    public static final String CODE = "dates_not_in_past";
    private static final Duration START_TOLERANCE = Duration.ofMinutes(5);

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckResult run(CheckContext context) {
        CheckVersion version = context.version();
        Instant now = context.now();
        Instant startsAt = version.startsAt();
        Instant endsAt = version.endsAt();

        if (startsAt == null || endsAt == null) {
            return CheckResult.fail(CODE, "Укажите даты начала и окончания мероприятия");
        }
        if (!endsAt.isAfter(now)) {
            return CheckResult.fail(CODE, "Дата окончания должна быть в будущем");
        }
        if (!endsAt.isAfter(startsAt)) {
            return CheckResult.fail(CODE, "Дата окончания должна быть позже даты начала");
        }

        if (context.mode() == CheckMode.CREATE) {
            if (startsAt.isBefore(now.minus(START_TOLERANCE))) {
                return CheckResult.fail(CODE, "Дата начала не может быть раньше текущей более чем на 5 минут");
            }
            return CheckResult.pass(CODE);
        }

        CheckVersion previousVersion = context.previousVersion();
        if (previousVersion == null || previousVersion.startsAt() == null) {
            return CheckResult.fail(CODE, "Не найдена предыдущая версия мероприятия");
        }

        boolean alreadyStarted = !previousVersion.startsAt().isAfter(now);
        if (alreadyStarted) {
            if (!startsAt.equals(previousVersion.startsAt())) {
                return CheckResult.fail(CODE, "Начавшееся мероприятие нельзя переносить по дате начала");
            }
            return CheckResult.pass(CODE);
        }
        if (startsAt.isBefore(now.minus(START_TOLERANCE))) {
            return CheckResult.fail(CODE, "Дата начала не может быть раньше текущей более чем на 5 минут");
        }
        return CheckResult.pass(CODE);
    }
}
