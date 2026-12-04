package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * GigaChat через OpenAI-совместимый chat/completions с OAuth-токеном и его кэшированием.
 */
public class GigaChatAgent implements ModerationAgent {

    private static final Duration TOKEN_REFRESH_MARGIN = Duration.ofSeconds(60);
    private static final Duration DEFAULT_TOKEN_LIFETIME = Duration.ofMinutes(30);

    private final RestClient restClient;
    private final String chatUrl;
    private final String authUrl;
    private final String clientId;
    private final String clientSecret;
    private final String scope;
    private final String model;
    private final Clock clock;
    private final AgentResponseJsonParser responseParser;

    private String accessToken;
    private Instant tokenExpiresAt;

    public GigaChatAgent(
            RestClient restClient,
            String chatUrl,
            String authUrl,
            String clientId,
            String clientSecret,
            String scope,
            String model,
            Clock clock,
            AgentResponseJsonParser responseParser
    ) {
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.chatUrl = Objects.requireNonNull(chatUrl, "chatUrl");
        this.authUrl = Objects.requireNonNull(authUrl, "authUrl");
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.scope = scope;
        this.model = Objects.requireNonNull(model, "model");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.responseParser = Objects.requireNonNull(responseParser, "responseParser");
    }

    @Override
    public AgentResponse assess(ModerationPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        try {
            ChatResponse response = restClient.post()
                    .uri(chatUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new ChatRequest(model, ChatMessage.forPrompt(prompt), 0.0))
                    .retrieve()
                    .body(ChatResponse.class);
            if (response == null || response.choices() == null || response.choices().isEmpty()
                    || response.choices().get(0) == null
                    || response.choices().get(0).message() == null) {
                throw ModerationAgentException.unavailable("GigaChat вернул пустой ответ");
            }
            return responseParser.parse(response.choices().get(0).message().content());
        } catch (ModerationAgentException exception) {
            throw exception;
        } catch (RestClientException | IllegalStateException exception) {
            throw ModerationAgentException.unavailable("GigaChat недоступен: " + exception.getMessage());
        }
    }

    private synchronized String accessToken() {
        Instant now = clock.instant();
        if (accessToken != null && tokenExpiresAt != null
                && now.isBefore(tokenExpiresAt.minus(TOKEN_REFRESH_MARGIN))) {
            return accessToken;
        }
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw ModerationAgentException.unavailable("GigaChat: не настроены client-id и client-secret");
        }

        String basicCredentials = Base64.getEncoder().encodeToString(
                (clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        OAuthResponse response = restClient.post()
                .uri(authUrl)
                .header(HttpHeaders.AUTHORIZATION, "Basic " + basicCredentials)
                .header("RqUID", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body("scope=" + URLEncoder.encode(scope == null ? "" : scope, StandardCharsets.UTF_8))
                .retrieve()
                .body(OAuthResponse.class);
        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            throw ModerationAgentException.unavailable("GigaChat не вернул OAuth-токен");
        }

        Instant expiresAt = response.expiresAt() != null && response.expiresAt() > 0
                ? Instant.ofEpochMilli(response.expiresAt())
                : now.plus(DEFAULT_TOKEN_LIFETIME);
        accessToken = response.accessToken();
        tokenExpiresAt = expiresAt;
        return accessToken;
    }

    private record ChatRequest(String model, List<ChatMessage> messages, double temperature) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(ChatMessage message) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OAuthResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_at") Long expiresAt
    ) {
    }
}
