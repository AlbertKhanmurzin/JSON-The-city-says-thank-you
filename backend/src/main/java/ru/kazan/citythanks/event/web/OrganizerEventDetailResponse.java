package ru.kazan.citythanks.event.web;

import ru.kazan.citythanks.event.domain.VerificationType;

import java.time.Instant;
import java.util.List;

public record OrganizerEventDetailResponse(
        String id,
        int currentVersion,
        String status,
        String verdict,
        String decisionSource,
        String organizerComment,
        String denyReason,
        List<OrganizerEventResponse.CheckFailure> checkFailures,
        List<String> warnings,
        List<String> lockedFields,
        OrganizerEventResponse.VersionData versionData,
        List<VersionHistoryItem> versionHistory,
        List<Participant> participants,
        List<Registration> registrations
) {

    public record VersionHistoryItem(
            int version,
            Instant createdAt,
            String createdBy,
            String title,
            int points,
            VerificationType verificationType,
            String status
    ) {
    }

    public record Participant(
            String participationId,
            String userId,
            String displayName,
            String status,
            int pointsAccrued,
            Instant participatedAt
    ) {
    }

    public record Registration(
            String registrationId,
            String userId,
            String displayName,
            String status,
            Instant registeredAt
    ) {
    }
}
