package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;

import java.time.Clock;

@Configuration
public class ModerationAgentConfiguration {

    @Bean
    @ConditionalOnProperty(
            prefix = "moderation.agent",
            name = "provider",
            havingValue = "mock",
            matchIfMissing = true
    )
    public ModerationAgent mockModerationAgent() {
        return new MockAgent();
    }

    @Bean
    @ConditionalOnProperty(prefix = "moderation.agent", name = "provider", havingValue = "ollama")
    public ModerationAgent ollamaModerationAgent(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${moderation.agent.ollama.base-url:http://localhost:11434}") String baseUrl,
            @Value("${moderation.agent.ollama.model:llama3.1}") String model
    ) {
        return new OllamaAgent(
                restClientBuilder.build(),
                joinUrl(baseUrl, "/api/chat"),
                model,
                new AgentResponseJsonParser(objectMapper)
        );
    }

    @Bean
    @ConditionalOnProperty(prefix = "moderation.agent", name = "provider", havingValue = "gigachat")
    public ModerationAgent gigaChatModerationAgent(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${moderation.agent.gigachat.base-url:https://gigachat.devices.sberbank.ru/api/v1}") String baseUrl,
            @Value("${moderation.agent.gigachat.auth-url:https://ngw.devices.sberbank.ru:9443/api/v2/oauth}") String authUrl,
            @Value("${moderation.agent.gigachat.client-id:}") String clientId,
            @Value("${moderation.agent.gigachat.client-secret:}") String clientSecret,
            @Value("${moderation.agent.gigachat.scope:GIGACHAT_API_PERS}") String scope,
            @Value("${moderation.agent.gigachat.model:GigaChat}") String model
    ) {
        return new GigaChatAgent(
                restClientBuilder.build(),
                joinUrl(baseUrl, "/chat/completions"),
                authUrl,
                clientId,
                clientSecret,
                scope,
                model,
                clock,
                new AgentResponseJsonParser(objectMapper)
        );
    }

    private static String joinUrl(String baseUrl, String path) {
        String normalized = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
        return normalized + path;
    }
}
