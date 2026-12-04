package ru.kazan.citythanks.participation.api;

import java.time.Instant;

public record ParticipantInfo(
        String participationId,
        String eventId,
        String userId,
        String status,
        int eventVersion,
        Instant createdAt
) {
}
