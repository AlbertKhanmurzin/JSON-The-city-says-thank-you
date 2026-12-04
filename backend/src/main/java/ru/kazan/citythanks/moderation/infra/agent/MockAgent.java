package ru.kazan.citythanks.moderation.infra.agent;

import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Детерминированный агент для демо и тестов. Управляется маркерами в тексте мероприятия.
 */
public class MockAgent implements ModerationAgent {

    public static final String TIMEOUT_MARKER = "[MOCK:TIMEOUT]";
    public static final String ERROR_MARKER = "[MOCK:ERROR]";
    public static final String INVALID_MARKER = "[MOCK:INVALID]";
    public static final String DENY_MARKER = "[MOCK:DENY]";
    public static final String REVIEW_MARKER = "[MOCK:REVIEW]";
    public static final String ALLOW_MARKER = "[MOCK:ALLOW]";

    private static final Set<String> SUPPORTED_DEFAULT_VERDICTS = Set.of("ALLOW", "REVIEW", "DENY");

    private final String defaultVerdict;

    public MockAgent() {
        this("ALLOW");
    }

    public MockAgent(String defaultVerdict) {
        Objects.requireNonNull(defaultVerdict, "defaultVerdict");
        if (!SUPPORTED_DEFAULT_VERDICTS.contains(defaultVerdict)) {
            throw new IllegalArgumentException("MockAgent поддерживает вердикты ALLOW, REVIEW и DENY");
        }
        this.defaultVerdict = defaultVerdict;
    }

    @Override
    public AgentResponse assess(ModerationPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        String text = prompt.userPrompt() == null ? "" : prompt.userPrompt().toUpperCase(Locale.ROOT);

        if (text.contains(TIMEOUT_MARKER)) {
            throw ModerationAgentException.timeout("MockAgent: имитация таймаута");
        }
        if (text.contains(ERROR_MARKER)) {
            throw ModerationAgentException.unavailable("MockAgent: имитация ошибки агента");
        }
        if (text.contains(INVALID_MARKER)) {
            return new AgentResponse(
                    "INVALID_RESPONSE",
                    "Некорректный ответ",
                    "",
                    List.of(),
                    null
            );
        }
        if (text.contains(DENY_MARKER)) {
            return denyResponse();
        }
        if (text.contains(REVIEW_MARKER)) {
            return reviewResponse();
        }
        if (text.contains(ALLOW_MARKER)) {
            return allowResponse();
        }
        return switch (defaultVerdict) {
            case "REVIEW" -> reviewResponse();
            case "DENY" -> denyResponse();
            default -> allowResponse();
        };
    }

    private static AgentResponse allowResponse() {
        return new AgentResponse(
                "ALLOW",
                "Мероприятие не вызывает вопросов.",
                "Обязательные поля заполнены, даты и баллы корректны, признаков нарушения нет.",
                List.of(),
                null
        );
    }

    private static AgentResponse reviewResponse() {
        return new AgentResponse(
                "REVIEW",
                "Мероприятие требует дополнительной проверки.",
                "Описание содержит недостаточно конкретные условия участия.",
                List.of(new RiskFlag(
                        "vague_conditions",
                        "description",
                        "Не указаны точка сбора и условия выдачи инвентаря"
                )),
                "Уточните описание мероприятия и условия участия."
        );
    }

    private static AgentResponse denyResponse() {
        return new AgentResponse(
                "DENY",
                "Мероприятие нарушает правила.",
                "Содержание мероприятия не соответствует правилам публикации.",
                List.of(new RiskFlag(
                        "policy_violation",
                        "description",
                        "Описание содержит недопустимые условия"
                )),
                "Мероприятие отклонено: описание не соответствует правилам."
        );
    }
}
