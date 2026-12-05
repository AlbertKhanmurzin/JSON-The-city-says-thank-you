package ru.kazan.citythanks.moderation.infra.agent;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlagFields;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OllamaResponseSchemaTest {

    @Test
    @SuppressWarnings("unchecked")
    void describesStrictAgentResponseContract() {
        Map<String, Object> schema = OllamaResponseSchema.jsonSchema();

        assertThat(schema).containsEntry("type", "object")
                .containsEntry("additionalProperties", false);
        assertThat((List<String>) schema.get("required"))
                .containsExactly("verdict", "summary", "reasoning", "riskFlags", "organizerComment");

        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        assertThat((List<String>) ((Map<String, Object>) properties.get("verdict")).get("enum"))
                .containsExactly("ALLOW", "DENY", "REVIEW");

        Map<String, Object> riskFlags = (Map<String, Object>) properties.get("riskFlags");
        Map<String, Object> riskFlag = (Map<String, Object>) riskFlags.get("items");
        assertThat((List<String>) riskFlag.get("required"))
                .containsExactly("code", "field", "comment");
        assertThat(riskFlag).containsEntry("additionalProperties", false);

        Map<String, Object> riskFlagProperties = (Map<String, Object>) riskFlag.get("properties");
        Map<String, Object> field = (Map<String, Object>) riskFlagProperties.get("field");
        assertThat((List<String>) field.get("type")).containsExactly("string", "null");
        assertThat((List<Object>) field.get("enum"))
                .containsAll(RiskFlagFields.ALLOWED.stream().sorted().toList())
                .containsNull();
    }
}
