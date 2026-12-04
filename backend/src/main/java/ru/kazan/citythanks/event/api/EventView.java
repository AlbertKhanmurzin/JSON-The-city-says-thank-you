package ru.kazan.citythanks.event.api;

import java.time.Instant;

public record EventView(
        String id,
        String organizerId,
        Instant createdAt,
        int currentVersion,
        int moderatorSeenVersion
) {
}
