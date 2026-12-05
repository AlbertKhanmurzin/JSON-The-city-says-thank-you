package ru.kazan.citythanks.moderation.api;

import java.time.Instant;
import java.util.List;

public record ModerationEventDetailResponse(
        String id,
        String organizerId,
        int currentVersion,
        int moderatorSeenVersion,
        boolean isNew,
        boolean isChanged,
        String group,
        ModerationBucket bucket,
        boolean agentNoIssues,
        ModerationVersionData currentVersionData,
        ModerationDecisionData activeDecision,
        List<VersionHistoryItem> versionHistory,
        List<ModerationDecisionData> decisionHistory,
        int registrationsCount,
        int participationsCount
) {

    public ModerationEventDetailResponse {
        versionHistory = versionHistory == null ? List.of() : List.copyOf(versionHistory);
        decisionHistory = decisionHistory == null ? List.of() : List.copyOf(decisionHistory);
    }

    public record VersionHistoryItem(
            int version,
            Instant createdAt,
            String createdBy,
            String title,
            int points,
            String verificationType,
            String status
    ) {
    }
}
