package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPromptBuilder;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;
import ru.kazan.citythanks.moderation.infra.VerdictRegistryConfiguration;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GigaChatAgentTest {

    private static final String CHAT_URL = "https://gigachat.test/api/v1/chat/completions";
    private static final String AUTH_URL = "https://gigachat.test/oauth";
    private static final Instant NOW = Instant.parse("2026-05-10T12:00:00Z");
    private static final String BASIC = "Basic " + Base64.getEncoder()
            .encodeToString("client-id:client-secret".getBytes(StandardCharsets.UTF_8));

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesAgentResponseAndCachesOauthToken() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GigaChatAgent agent = new GigaChatAgent(
                builder.build(),
                CHAT_URL,
                AUTH_URL,
                "client-id",
                "client-secret",
                "GIGACHAT_API_PERS",
                "GigaChat",
                Clock.fixed(NOW, ZoneOffset.UTC),
                new AgentResponseJsonParser(objectMapper)
        );
        server.expect(requestTo(AUTH_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, BASIC))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("scope=GIGACHAT_API_PERS")))
                .andRespond(withSuccess(tokenJson(), MediaType.APPLICATION_JSON));
        server.expect(requestTo(CHAT_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"model\":\"GigaChat\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"role\":\"system\"")))
                .andRespond(withSuccess(chatJson(agentJson()), MediaType.APPLICATION_JSON));
        server.expect(requestTo(CHAT_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
                .andRespond(withSuccess(chatJson(agentJson()), MediaType.APPLICATION_JSON));

        AgentResponse first = agent.assess(prompt());
        AgentResponse second = agent.assess(prompt());

        server.verify();
        assertThat(first.verdict()).isEqualTo("REVIEW");
        assertThat(first.summary()).isEqualTo("Нужна проверка");
        assertThat(first.riskFlags()).hasSize(1);
        assertThat(second.verdict()).isEqualTo("REVIEW");
    }

    @Test
    void wrapsNetworkErrorAsUnavailable() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GigaChatAgent agent = new GigaChatAgent(
                builder.build(),
                CHAT_URL,
                AUTH_URL,
                "client-id",
                "client-secret",
                "GIGACHAT_API_PERS",
                "GigaChat",
                Clock.fixed(NOW, ZoneOffset.UTC),
                new AgentResponseJsonParser(objectMapper)
        );
        server.expect(requestTo(AUTH_URL))
                .andRespond(withSuccess(tokenJson(), MediaType.APPLICATION_JSON));
        server.expect(requestTo(CHAT_URL))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> agent.assess(prompt()))
                .isInstanceOfSatisfying(ModerationAgentException.class,
                        exception -> assertThat(exception.reason())
                                .isEqualTo(ModerationAgentException.Reason.UNAVAILABLE));
        server.verify();
    }

    private ModerationPrompt prompt() {
        VerdictRegistry registry = new VerdictRegistryConfiguration().verdictRegistry();
        return new ModerationPromptBuilder(registry).build(
                CheckFixtures.survey(),
                List.of(CheckResult.pass("required_fields"))
        );
    }

    private String tokenJson() throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "access_token", "token-1",
                "expires_at", NOW.plusSeconds(3600).toEpochMilli()
        ));
    }

    private String chatJson(String agentJson) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of(
                        "message", Map.of("role", "assistant", "content", agentJson)
                ))
        ));
    }

    private static String agentJson() {
        return """
                {
                  "verdict": "REVIEW",
                  "summary": "Нужна проверка",
                  "reasoning": "Описание неполное",
                  "riskFlags": [
                    { "code": "vague_conditions", "field": "description", "comment": "Нет точки сбора" }
                  ],
                  "organizerComment": "Уточните описание"
                }
                """;
    }
}
