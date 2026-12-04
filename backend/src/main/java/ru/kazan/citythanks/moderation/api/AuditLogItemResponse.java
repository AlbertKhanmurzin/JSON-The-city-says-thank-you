package ru.kazan.citythanks.moderation.api;

import java.time.Instant;

public record AuditLogItemResponse(
        String id,
        Instant ts,
        String actor,
        String action,
        String entity,
        String entityId,
        String details
) {
}
