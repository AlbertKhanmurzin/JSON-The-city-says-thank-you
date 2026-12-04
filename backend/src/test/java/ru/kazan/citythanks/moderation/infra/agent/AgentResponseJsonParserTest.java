package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AgentResponseJsonParserTest {

    private final AgentResponseJsonParser parser = new AgentResponseJsonParser(new ObjectMapper());

    @Test
    void parsesPlainJsonResponse() {
        var response = parser.parse("""
                {
                  "verdict": "REVIEW",
                  "summary": "Нужна проверка",
                  "reasoning": "Описание неполное",
                  "riskFlags": [
                    { "code": "vague_conditions", "field": "description", "comment": "Нет точки сбора" }
                  ],
                  "organizerComment": "Уточните описание"
                }
                """);

        assertThat(response.verdict()).isEqualTo("REVIEW");
        assertThat(response.summary()).isEqualTo("Нужна проверка");
        assertThat(response.riskFlags()).hasSize(1);
        assertThat(response.riskFlags().get(0).field()).isEqualTo("description");
        assertThat(response.organizerComment()).isEqualTo("Уточните описание");
    }

    @Test
    void parsesJsonInMarkdownFence() {
        var response = parser.parse("""
                ```json
                {"verdict":"ALLOW","summary":"Ок","reasoning":"Причин для отказа нет","riskFlags":[]}
                ```
                """);

        assertThat(response.verdict()).isEqualTo("ALLOW");
        assertThat(response.riskFlags()).isEmpty();
    }

    @Test
    void returnsInvalidResponseForBrokenJson() {
        var response = parser.parse("это не JSON");

        assertThat(response.verdict()).isNull();
        assertThat(response.summary()).isNull();
        assertThat(response.riskFlags()).isEmpty();
    }
}
