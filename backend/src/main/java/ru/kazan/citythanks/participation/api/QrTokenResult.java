package ru.kazan.citythanks.participation.api;

import java.time.Instant;

public record QrTokenResult(
        String id,
        String eventId,
        String token,
        Instant createdAt,
        Instant revokedAt
) {
}
