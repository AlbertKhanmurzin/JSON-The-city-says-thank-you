package ru.kazan.citythanks.moderation.domain.agent;

import java.util.List;

/**
 * Проверенный ответ агента. При некорректном ответе содержит fallback-вердикт из реестра.
 */
public record AgentAssessment(
        String verdict,
        String summary,
        String reasoning,
        List<RiskFlag> riskFlags,
        String organizerComment,
        boolean fallbackUsed,
        List<String> validationErrors
) {

    public AgentAssessment {
        riskFlags = riskFlags == null ? List.of() : List.copyOf(riskFlags);
        validationErrors = validationErrors == null ? List.of() : List.copyOf(validationErrors);
    }
}
