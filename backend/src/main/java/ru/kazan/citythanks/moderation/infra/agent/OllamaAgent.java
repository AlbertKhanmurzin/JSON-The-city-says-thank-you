package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;

import java.util.List;
import java.util.Objects;

/**
 * Ollama через /api/chat с ответом в JSON.
 */
public class OllamaAgent implements ModerationAgent {

    private final RestClient restClient;
    private final String chatUrl;
    private final String model;
    private final AgentResponseJsonParser responseParser;

    public OllamaAgent(
            RestClient restClient,
            String chatUrl,
            String model,
            AgentResponseJsonParser responseParser
    ) {
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.chatUrl = Objects.requireNonNull(chatUrl, "chatUrl");
        this.model = Objects.requireNonNull(model, "model");
        this.responseParser = Objects.requireNonNull(responseParser, "responseParser");
    }

    @Override
    public AgentResponse assess(ModerationPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        try {
            ChatResponse response = restClient.post()
                    .uri(chatUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(new ChatRequest(model, ChatMessage.forPrompt(prompt), false, "json"))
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

    private record ChatRequest(String model, List<ChatMessage> messages, boolean stream, String format) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(ChatMessage message) {
    }
}
