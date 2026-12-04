package ru.kazan.citythanks.participation.api;

import java.time.Instant;

public record RegistrationInfo(
        String registrationId,
        String eventId,
        String userId,
        String status,
        Instant registeredAt,
        Instant cancelledAt,
        Instant checkedInAt
) {
}
