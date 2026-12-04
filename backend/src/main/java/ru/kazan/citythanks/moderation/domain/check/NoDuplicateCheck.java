package ru.kazan.citythanks.moderation.domain.check;

import ru.kazan.citythanks.moderation.domain.Check;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckVersion;

import java.time.Instant;
import java.util.Locale;

public final class NoDuplicateCheck implements Check {

    public static final String CODE = "no_duplicate";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckResult run(CheckContext context) {
        CheckVersion version = context.version();
        if (isBlank(version.title()) || version.startsAt() == null || version.endsAt() == null) {
            return CheckResult.pass(CODE);
        }

        String normalizedTitle = normalizeTitle(version.title());
        for (CheckVersion existing : context.organizerCurrentVersions()) {
            if (existing == null || existing.eventId() == null || existing.eventId().equals(version.eventId())) {
                continue;
            }
            if (isDuplicate(version, existing, normalizedTitle)) {
                return CheckResult.fail(CODE, "Мероприятие с таким названием и датами уже существует");
            }
        }
        return CheckResult.pass(CODE);
    }

    private static boolean isDuplicate(CheckVersion target, CheckVersion existing, String normalizedTargetTitle) {
        if (isBlank(existing.title()) || existing.startsAt() == null || existing.endsAt() == null) {
            return false;
        }
        if (!normalizedTargetTitle.equals(normalizeTitle(existing.title()))) {
            return false;
        }
        Instant startsAt = target.startsAt();
        Instant endsAt = target.endsAt();
        return startsAt.equals(existing.startsAt()) && endsAt.equals(existing.endsAt());
    }

    private static String normalizeTitle(String title) {
        return title.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
