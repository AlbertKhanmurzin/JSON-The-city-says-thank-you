package ru.kazan.citythanks.moderation.domain.agent;

public interface ModerationAgent {

    /**
     * @throws ModerationAgentException при сетевой ошибке, таймауте или неподходящем ответе провайдера
     */
    AgentResponse assess(ModerationPrompt prompt);
}
