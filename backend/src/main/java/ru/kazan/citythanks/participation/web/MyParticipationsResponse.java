package ru.kazan.citythanks.participation.web;

import java.time.Instant;
import java.util.List;

public record MyParticipationsResponse(
        List<RegistrationItem> registrations,
        List<ParticipationItem> participations
) {

    public MyParticipationsResponse {
        registrations = List.copyOf(registrations);
        participations = List.copyOf(participations);
    }

    public record RegistrationItem(
            String registrationId,
            String eventId,
            String eventTitle,
            String status,
            Instant registeredAt,
            Instant cancelledAt,
            Instant checkedInAt
    ) {
    }

    public record ParticipationItem(
            String participationId,
            String eventId,
            String eventTitle,
            int eventVersion,
            String status,
            int pointsAccrued,
            Instant createdAt
    ) {
    }
}
