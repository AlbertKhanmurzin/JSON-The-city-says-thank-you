package ru.kazan.citythanks.moderation.infra.agent;

import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;

import java.util.List;

record ChatMessage(String role, String content) {

    static List<ChatMessage> forPrompt(ModerationPrompt prompt) {
        return List.of(
                new ChatMessage("system", prompt.systemPrompt()),
                new ChatMessage("user", prompt.userPrompt())
        );
    }
}
