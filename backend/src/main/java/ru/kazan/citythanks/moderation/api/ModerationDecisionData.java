package ru.kazan.citythanks.moderation.api;

import java.time.Instant;
import java.util.List;

public record ModerationDecisionData(
        String id,
        int eventVersion,
        String verdict,
        String source,
        String summary,
        String reasoning,
        List<RiskFlagData> riskFlags,
        String organizerComment,
        List<CheckResultData> checkResults,
        String reason,
        String pointsPolicy,
        Instant createdAt
) {

    public ModerationDecisionData {
        riskFlags = riskFlags == null ? List.of() : List.copyOf(riskFlags);
        checkResults = checkResults == null ? List.of() : List.copyOf(checkResults);
    }

    public record RiskFlagData(String code, String field, String comment) {
    }

    public record CheckResultData(String code, String status, String message) {
    }
}
