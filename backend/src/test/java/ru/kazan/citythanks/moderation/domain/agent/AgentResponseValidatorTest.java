package ru.kazan.citythanks.moderation.domain.agent;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;
import ru.kazan.citythanks.moderation.infra.VerdictRegistryConfiguration;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AgentResponseValidatorTest {

    private final VerdictRegistry registry = new VerdictRegistryConfiguration().verdictRegistry();
    private final AgentResponseValidator validator = new AgentResponseValidator(registry);

    @Test
    void acceptsValidAllowResponse() {
        AgentAssessment assessment = validator.validate(
                new AgentResponse("ALLOW", "Вопросов нет", "Обоснование", List.of(), null));

        assertThat(assessment.fallbackUsed()).isFalse();
        assertThat(assessment.verdict()).isEqualTo("ALLOW");
        assertThat(assessment.summary()).isEqualTo("Вопросов нет");
        assertThat(assessment.riskFlags()).isEmpty();
        assertThat(assessment.validationErrors()).isEmpty();
    }

    @Test
    void acceptsValidReviewWithOrganizerComment() {
        AgentAssessment assessment = validator.validate(new AgentResponse(
                "REVIEW",
                "Нужна проверка",
                "Описание неполное",
                List.of(new RiskFlag("vague_conditions", "description", "Нет точки сбора")),
                "Уточните описание"
        ));

        assertThat(assessment.fallbackUsed()).isFalse();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.riskFlags()).hasSize(1);
        assertThat(assessment.riskFlags().get(0).field()).isEqualTo("description");
        assertThat(assessment.organizerComment()).isEqualTo("Уточните описание");
    }

    @Test
    void fallsBackToReviewForUnknownVerdict() {
        AgentAssessment assessment = validator.validate(
                new AgentResponse("MADE_UP", "Сводка", "Обоснование", List.of(), null));

        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.riskFlags())
                .extracting(RiskFlag::code)
                .containsExactly("invalid_llm_output");
        assertThat(assessment.validationErrors()).anyMatch(error -> error.contains("Неизвестный вердикт"));
    }

    @Test
    void fallsBackToReviewForInvalidRiskFlagField() {
        AgentAssessment assessment = validator.validate(new AgentResponse(
                "ALLOW",
                "Сводка",
                "Обоснование",
                List.of(new RiskFlag("suspicious", "unknown_field", "Комментарий")),
                null
        ));

        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.validationErrors())
                .anyMatch(error -> error.contains("riskFlags.field"));
    }

    @Test
    void fallsBackToReviewWhenReviewHasNoOrganizerComment() {
        AgentAssessment assessment = validator.validate(
                new AgentResponse("REVIEW", "Сводка", "Обоснование", List.of(), "   "));

        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.validationErrors())
                .anyMatch(error -> error.contains("organizerComment"));
    }

    @Test
    void fallsBackToReviewWhenSummaryIsTooLong() {
        AgentAssessment assessment = validator.validate(new AgentResponse(
                "ALLOW",
                "я".repeat(ModerationPromptBuilder.MAX_SUMMARY_LENGTH + 1),
                "Обоснование",
                List.of(),
                null
        ));

        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.validationErrors())
                .anyMatch(error -> error.contains("summary"));
    }

    @Test
    void acceptsNewVerdictAddedToRegistry() {
        List<VerdictDefinition> definitions = new ArrayList<>(registry.definitions());
        definitions.add(new VerdictDefinition(
                "ESCALATE",
                "Требуется проверка руководителем",
                false,
                true,
                true,
                false
        ));
        AgentResponseValidator customValidator = new AgentResponseValidator(new VerdictRegistry(definitions));

        AgentAssessment assessment = customValidator.validate(new AgentResponse(
                "ESCALATE",
                "Нужна эскалация",
                "Сложный случай",
                List.of(),
                "Ожидайте проверки"
        ));

        assertThat(assessment.fallbackUsed()).isFalse();
        assertThat(assessment.verdict()).isEqualTo("ESCALATE");
    }

    @Test
    void fallsBackWhenResponseIsMissing() {
        AgentAssessment assessment = validator.validate(null);

        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.validationErrors()).contains("Ответ агента отсутствует");
    }

    @Test
    void acceptsNullRiskFlagsAsEmptyList() {
        AgentAssessment assessment = validator.validate(
                new AgentResponse("DENY", "Нарушение", "Описание нарушает правила", null, "Причина"));

        assertThat(assessment.fallbackUsed()).isFalse();
        assertThat(assessment.verdict()).isEqualTo("DENY");
        assertThat(assessment.riskFlags()).isEmpty();
    }
}
