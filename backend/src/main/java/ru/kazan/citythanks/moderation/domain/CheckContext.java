package ru.kazan.citythanks.moderation.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record CheckContext(
        CheckMode mode,
        Instant now,
        CheckVersion version,
        CheckVersion previousVersion,
        List<CheckVersion> organizerCurrentVersions,
        int eventsCreatedInLast24Hours,
        int maxPointsPerEvent,
        int maxEventsPerDay
) {

    public CheckContext {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(version, "version");
        organizerCurrentVersions = organizerCurrentVersions == null
                ? List.of()
                : List.copyOf(organizerCurrentVersions);
        if (eventsCreatedInLast24Hours < 0) {
            throw new IllegalArgumentException("eventsCreatedInLast24Hours не может быть отрицательным");
        }
        if (maxPointsPerEvent <= 0) {
            throw new IllegalArgumentException("maxPointsPerEvent должен быть положительным");
        }
        if (maxEventsPerDay <= 0) {
            throw new IllegalArgumentException("maxEventsPerDay должен быть положительным");
        }
    }
}
