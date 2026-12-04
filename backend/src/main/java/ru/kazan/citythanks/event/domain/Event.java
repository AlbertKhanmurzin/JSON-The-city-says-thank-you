package ru.kazan.citythanks.event.domain;

import java.time.Instant;
import java.util.Objects;

public record Event(
        String id,
        String organizerId,
        Instant createdAt,
        int currentVersion,
        int moderatorSeenVersion
) {

    public Event {
        requireText(id, "id");
        requireText(organizerId, "organizerId");
        Objects.requireNonNull(createdAt, "createdAt");
        if (currentVersion < 1) {
            throw new IllegalArgumentException("currentVersion должна быть не меньше 1");
        }
        if (moderatorSeenVersion < 0) {
            throw new IllegalArgumentException("moderatorSeenVersion не может быть отрицательной");
        }
    }

    public static Event created(String id, String organizerId, Instant createdAt) {
        return new Event(id, organizerId, createdAt, 1, 0);
    }

    public Event withCurrentVersion(int newCurrentVersion) {
        return new Event(id, organizerId, createdAt, newCurrentVersion, moderatorSeenVersion);
    }

    public Event withModeratorSeenVersion(int newModeratorSeenVersion) {
        int normalized = Math.min(
                Math.max(moderatorSeenVersion, newModeratorSeenVersion),
                currentVersion
        );
        return new Event(id, organizerId, createdAt, currentVersion, normalized);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
