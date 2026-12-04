package ru.kazan.citythanks.moderation.domain.agent;

import java.util.List;

/**
 * Сырой ответ LLM-агента до валидации.
 */
public record AgentResponse(
        String verdict,
        String summary,
        String reasoning,
        List<RiskFlag> riskFlags,
        String organizerComment
) {

    public AgentResponse {
        if (riskFlags != null) {
            riskFlags = List.copyOf(riskFlags);
        }
    }
}
