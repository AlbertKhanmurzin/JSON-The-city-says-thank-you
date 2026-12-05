package ru.kazan.citythanks.moderation.infra.agent;

import java.util.Objects;

/**
 * Параметры генерации и проверки ответа Ollama.
 */
public record OllamaAgentSettings(
        Object responseFormat,
        double temperature,
        int seed,
        int numPredict,
        int retries
) {

    public OllamaAgentSettings {
        Objects.requireNonNull(responseFormat, "responseFormat");
        if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
            throw new IllegalArgumentException("moderation.agent.ollama.temperature должен быть в диапазоне 0..2");
        }
        if (numPredict < 1) {
            throw new IllegalArgumentException("moderation.agent.ollama.num-predict должен быть положительным");
        }
        if (retries < 0) {
            throw new IllegalArgumentException("moderation.agent.ollama.retries не может быть отрицательным");
        }
    }
}
