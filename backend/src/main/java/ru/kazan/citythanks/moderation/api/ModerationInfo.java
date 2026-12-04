package ru.kazan.citythanks.moderation.api;

import java.util.List;

/**
 * Безопасное для организатора представление состояния модерации.
 * Внутренние summary/reasoning/riskFlags сюда не попадают.
 */
public record ModerationInfo(
        ModerationStatus status,
        String verdict,
        String decisionSource,
        String organizerComment,
        String denyReason,
        List<CheckResultInfo> checkFailures,
        boolean agentNoIssues,
        boolean priority
) {

    public ModerationInfo {
        checkFailures = checkFailures == null ? List.of() : List.copyOf(checkFailures);
    }

    public static ModerationInfo checking() {
        return new ModerationInfo(
                ModerationStatus.CHECKING, null, null, null, null, List.of(), false, false);
    }
}
