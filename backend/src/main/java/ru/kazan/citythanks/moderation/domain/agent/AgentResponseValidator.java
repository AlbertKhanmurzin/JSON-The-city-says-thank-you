package ru.kazan.citythanks.moderation.domain.agent;

import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class AgentResponseValidator {

    private static final int MAX_FALLBACK_DETAILS_LENGTH = 500;
    private static final String INVALID_OUTPUT_CODE = "invalid_llm_output";

    private final VerdictRegistry verdictRegistry;

    public AgentResponseValidator(VerdictRegistry verdictRegistry) {
        this.verdictRegistry = Objects.requireNonNull(verdictRegistry, "verdictRegistry");
    }

    public AgentAssessment validate(AgentResponse response) {
        if (response == null) {
            return fallback(List.of("Ответ агента отсутствует"));
        }

        List<String> errors = new ArrayList<>();
        String verdict = trimToNull(response.verdict());
        VerdictDefinition definition = null;
        if (verdict == null) {
            errors.add("verdict не указан");
        } else {
            definition = verdictRegistry.find(verdict).orElse(null);
            if (definition == null) {
                errors.add("Неизвестный вердикт: " + verdict);
            }
        }

        String summary = trimToNull(response.summary());
        if (summary == null) {
            errors.add("summary не указан");
        } else if (summary.length() > ModerationPromptBuilder.MAX_SUMMARY_LENGTH) {
            errors.add("summary длиннее " + ModerationPromptBuilder.MAX_SUMMARY_LENGTH + " символов");
        }

        String reasoning = trimToNull(response.reasoning());
        if (reasoning == null) {
            errors.add("reasoning не указан");
        }

        List<RiskFlag> riskFlags = validateRiskFlags(response.riskFlags(), errors);
        String organizerComment = trimToNull(response.organizerComment());
        if (definition != null && definition.requiresOrganizerComment() && organizerComment == null) {
            errors.add("organizerComment обязателен для вердикта " + definition.code());
        }

        if (!errors.isEmpty()) {
            return fallback(errors);
        }
        return new AgentAssessment(
                definition.code(),
                summary,
                reasoning,
                riskFlags,
                organizerComment,
                false,
                List.of()
        );
    }

    private static List<RiskFlag> validateRiskFlags(List<RiskFlag> rawRiskFlags, List<String> errors) {
        if (rawRiskFlags == null) {
            return List.of();
        }
        List<RiskFlag> validated = new ArrayList<>();
        for (RiskFlag riskFlag : rawRiskFlags) {
            if (riskFlag == null) {
                errors.add("riskFlags содержит null");
                continue;
            }
            String code = trimToNull(riskFlag.code());
            String field = trimToNull(riskFlag.field());
            String comment = trimToNull(riskFlag.comment());
            if (code == null) {
                errors.add("riskFlags.code не указан");
            }
            if (comment == null) {
                errors.add("riskFlags.comment не указан");
            }
            if (field != null && !RiskFlagFields.ALLOWED.contains(field)) {
                errors.add("Недопустимое поле riskFlags.field: " + field);
            }
            validated.add(new RiskFlag(code, field, comment));
        }
        return List.copyOf(validated);
    }

    private AgentAssessment fallback(List<String> errors) {
        VerdictDefinition fallback = verdictRegistry.fallbackDefinition();
        String details = truncate(String.join("; ", errors), MAX_FALLBACK_DETAILS_LENGTH);
        return new AgentAssessment(
                fallback.code(),
                "Ответ LLM некорректен, требуется ручная проверка",
                "Автоматическая проверка переведена в ручной режим: " + details,
                List.of(new RiskFlag(INVALID_OUTPUT_CODE, null, details)),
                "Мероприятие отправлено модератору на ручную проверку.",
                true,
                errors
        );
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 1) + "…";
    }
}
