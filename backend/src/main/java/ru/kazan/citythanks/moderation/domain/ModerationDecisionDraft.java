package ru.kazan.citythanks.moderation.domain;

import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;

import java.util.List;
import java.util.Map;

public record ModerationDecisionDraft(
        String eventId,
        int eventVersion,
        String verdict,
        DecisionSource source,
        String summary,
        String reasoning,
        List<RiskFlag> riskFlags,
        String organizerComment,
        List<CheckResult> checkResults,
        String reason,
        PointsPolicy pointsPolicy,
        Map<String, Object> llmMeta,
        String authorId
) {

    public ModerationDecisionDraft {
        riskFlags = riskFlags == null ? List.of() : List.copyOf(riskFlags);
        checkResults = checkResults == null ? List.of() : List.copyOf(checkResults);
        llmMeta = llmMeta == null ? Map.of() : Map.copyOf(llmMeta);
    }
}
