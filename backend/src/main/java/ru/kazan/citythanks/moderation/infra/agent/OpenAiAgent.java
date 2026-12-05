package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeoutException;

/**
 * OpenAI-совместимый chat/completions с авторизацией по API-ключу.
 */
public class OpenAiAgent implements ModerationAgent {

    private static final Map<String, String> JSON_OBJECT_RESPONSE_FORMAT = Map.of("type", "json_object");

    private final RestClient restClient;
    private final String chatUrl;
    private final String apiKey;
    private final String model;
    private final double temperature;
    private final Object responseFormat;
    private final AgentResponseJsonParser responseParser;

    public OpenAiAgent(
            RestClient restClient,
            String chatUrl,
            String apiKey,
            String model,
            double temperature,
            boolean structuredOutput,
            AgentResponseJsonParser responseParser
    ) {
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.chatUrl = Objects.requireNonNull(chatUrl, "chatUrl");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("moderation.agent.openai.api-key не задан");
        }
        if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
            throw new IllegalArgumentException("moderation.agent.openai.temperature должен быть в диапазоне 0..2");
        }
        this.apiKey = apiKey.strip();
        this.model = Objects.requireNonNull(model, "model");
        this.temperature = temperature;
        this.responseFormat = structuredOutput ? JSON_OBJECT_RESPONSE_FORMAT : null;
        this.responseParser = Objects.requireNonNull(responseParser, "responseParser");
    }

    @Override
    public AgentResponse assess(ModerationPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        try {
            ChatResponse response = restClient.post()
                    .uri(chatUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new ChatRequest(
                            model,
                            ChatMessage.forPrompt(prompt),
                            temperature,
                            false,
                            responseFormat
                    ))
                    .retrieve()
                    .body(ChatResponse.class);
            if (response == null || response.choices() == null || response.choices().isEmpty()
                    || response.choices().get(0) == null
                    || response.choices().get(0).message() == null) {
                throw ModerationAgentException.unavailable("OpenAI вернул пустой ответ");
            }
            Choice choice = response.choices().get(0);
            Message message = choice.message();
            if (message.refusal() != null && !message.refusal().isBlank()) {
                return responseParser.parse(null);
            }
            if ("length".equals(choice.finishReason())) {
                return responseParser.parse(null);
            }
            return responseParser.parse(message.content());
        } catch (ModerationAgentException exception) {
            throw exception;
        } catch (RestClientException | IllegalStateException exception) {
            if (isTimeout(exception)) {
                throw ModerationAgentException.timeout("OpenAI не ответил вовремя: " + exception.getMessage());
            }
            throw ModerationAgentException.unavailable("OpenAI недоступен: " + exception.getMessage());
        }
    }

    private static boolean isTimeout(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof HttpTimeoutException
                    || current instanceof SocketTimeoutException
                    || current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record ChatRequest(
            String model,
            List<ChatMessage> messages,
            double temperature,
            boolean stream,
            @JsonProperty("response_format") Object responseFormat
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(
            Message message,
            @JsonProperty("finish_reason") String finishReason
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Message(String content, String refusal) {
    }
}
