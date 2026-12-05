package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.kazan.citythanks.moderation.domain.agent.AgentAssessment;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponseValidator;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Ollama через /api/chat с ответом в JSON.
 */
public class OllamaAgent implements ModerationAgent {

    private final RestClient restClient;
    private final String chatUrl;
    private final String model;
    private final AgentResponseJsonParser responseParser;
    private final AgentResponseValidator responseValidator;
    private final Object responseFormat;
    private final Map<String, Object> options;
    private final int retries;

    public OllamaAgent(
            RestClient restClient,
            String chatUrl,
            String model,
            AgentResponseJsonParser responseParser
    ) {
        this(
                restClient,
                chatUrl,
                model,
                responseParser,
                null,
                new OllamaAgentSettings("json", 0.0, 42, 1024, 0)
        );
    }

    public OllamaAgent(
            RestClient restClient,
            String chatUrl,
            String model,
            AgentResponseJsonParser responseParser,
            AgentResponseValidator responseValidator,
            OllamaAgentSettings settings
    ) {
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.chatUrl = Objects.requireNonNull(chatUrl, "chatUrl");
        this.model = Objects.requireNonNull(model, "model");
        this.responseParser = Objects.requireNonNull(responseParser, "responseParser");
        this.responseValidator = responseValidator;
        OllamaAgentSettings generation = Objects.requireNonNull(settings, "settings");
        this.responseFormat = generation.responseFormat();
        this.retries = generation.retries();
        this.options = Map.of(
                "temperature", generation.temperature(),
                "seed", generation.seed(),
                "num_predict", generation.numPredict()
        );
    }

    @Override
    public AgentResponse assess(ModerationPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        AgentResponse response = request(prompt);
        if (responseValidator == null) {
            return response;
        }
        AgentAssessment assessment = responseValidator.validate(response);
        int attemptsLeft = retries;
        while (attemptsLeft > 0 && assessment.fallbackUsed()) {
            response = request(withValidationFeedback(prompt));
            assessment = responseValidator.validate(response);
            attemptsLeft--;
        }
        return response;
    }

    private AgentResponse request(ModerationPrompt prompt) {
        try {
            ChatResponse response = restClient.post()
                    .uri(chatUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new ChatRequest(model, ChatMessage.forPrompt(prompt), false, responseFormat, options))
                    .retrieve()
                    .body(ChatResponse.class);
            if (response == null || response.message() == null) {
                throw ModerationAgentException.unavailable("Ollama вернул пустой ответ");
            }
            return responseParser.parse(response.message().content());
        } catch (ModerationAgentException exception) {
            throw exception;
        } catch (RestClientException | IllegalStateException exception) {
            throw ModerationAgentException.unavailable("Ollama недоступен: " + exception.getMessage());
        }
    }

    private static ModerationPrompt withValidationFeedback(ModerationPrompt prompt) {
        return new ModerationPrompt(
                prompt.systemPrompt()
                        + "\n\nПредыдущий ответ не прошёл проверку. Верни строго один JSON-объект по схеме: "
                        + "verdict ALLOW, DENY или REVIEW; непустые summary и reasoning; riskFlags — массив объектов "
                        + "с code и comment; для REVIEW заполни organizerComment.",
                prompt.userPrompt()
        );
    }

    private record ChatRequest(
            String model,
            List<ChatMessage> messages,
            boolean stream,
            Object format,
            Map<String, Object> options
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(ChatMessage message) {
    }
}
