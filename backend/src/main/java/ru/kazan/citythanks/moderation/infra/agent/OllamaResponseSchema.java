package ru.kazan.citythanks.moderation.infra.agent;

import ru.kazan.citythanks.moderation.domain.agent.RiskFlagFields;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON Schema ответа агента для structured output Ollama.
 * Ограничивает вердикты, поля riskFlags и обязательные поля до этапа валидации.
 */
final class OllamaResponseSchema {

    static final List<String> VERDICTS = List.of("ALLOW", "DENY", "REVIEW");

    private OllamaResponseSchema() {
    }

    static Map<String, Object> jsonSchema() {
        Map<String, Object> properties = map(
                "verdict", map(
                        "type", "string",
                        "enum", VERDICTS
                ),
                "summary", map("type", "string"),
                "reasoning", map("type", "string"),
                "riskFlags", map(
                        "type", "array",
                        "items", map(
                                "type", "object",
                                "properties", map(
                                        "code", map("type", "string"),
                                        "field", map(
                                                "type", List.of("string", "null"),
                                                "enum", riskFlagFields()
                                        ),
                                        "comment", map("type", "string")
                                ),
                                "required", List.of("code", "field", "comment"),
                                "additionalProperties", false
                        )
                ),
                "organizerComment", map("type", List.of("string", "null"))
        );
        return map(
                "type", "object",
                "properties", properties,
                "required", List.of("verdict", "summary", "reasoning", "riskFlags", "organizerComment"),
                "additionalProperties", false
        );
    }

    private static List<Object> riskFlagFields() {
        List<Object> fields = new ArrayList<>(RiskFlagFields.ALLOWED.stream().sorted().toList());
        fields.add(null);
        return Collections.unmodifiableList(fields);
    }

    private static Map<String, Object> map(Object... entries) {
        if (entries.length % 2 != 0) {
            throw new IllegalArgumentException("Ожидается чётное число элементов");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            result.put((String) entries[index], entries[index + 1]);
        }
        return Collections.unmodifiableMap(result);
    }
}
