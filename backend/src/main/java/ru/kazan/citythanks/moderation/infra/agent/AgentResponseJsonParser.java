package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Разбирает текстовый ответ LLM в AgentResponse. Некорректный JSON превращается в пустой ответ,
 * который затем валидатор переводит в REVIEW (invalid_llm_output).
 */
public final class AgentResponseJsonParser {

    private final ObjectMapper objectMapper;

    public AgentResponseJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
    }

    public AgentResponse parse(String content) {
        if (content == null || content.isBlank()) {
            return invalid();
        }
        try {
            JsonNode root = objectMapper.readTree(stripCodeFences(content));
            if (root == null || !root.isObject()) {
                return invalid();
            }
            List<RiskFlag> riskFlags = parseRiskFlags(root.get("riskFlags"));
            if (riskFlags == null) {
                return invalid();
            }
            return new AgentResponse(
                    text(root, "verdict"),
                    text(root, "summary"),
                    text(root, "reasoning"),
                    riskFlags,
                    text(root, "organizerComment")
            );
        } catch (Exception exception) {
            return invalid();
        }
    }

    private List<RiskFlag> parseRiskFlags(JsonNode riskFlagsNode) {
        if (riskFlagsNode == null || riskFlagsNode.isNull()) {
            return List.of();
        }
        if (!riskFlagsNode.isArray()) {
            return null;
        }
        List<RiskFlag> riskFlags = new ArrayList<>();
        for (JsonNode riskFlagNode : riskFlagsNode) {
            if (!riskFlagNode.isObject()) {
                return null;
            }
            riskFlags.add(new RiskFlag(
                    text(riskFlagNode, "code"),
                    text(riskFlagNode, "field"),
                    text(riskFlagNode, "comment")
            ));
        }
        return List.copyOf(riskFlags);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String stripCodeFences(String content) {
        String trimmed = content.trim();
        if (!trimmed.startsWith("```")) {
            return trimmed;
        }
        int firstLineEnd = trimmed.indexOf('\n');
        if (firstLineEnd >= 0) {
            trimmed = trimmed.substring(firstLineEnd + 1);
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private static AgentResponse invalid() {
        return new AgentResponse(null, null, null, List.of(), null);
    }
}
