package ru.kazan.citythanks.moderation.infra.agent;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckVersion;
import ru.kazan.citythanks.moderation.domain.agent.AgentAssessment;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponseValidator;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPromptBuilder;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;
import ru.kazan.citythanks.moderation.infra.VerdictRegistryConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MockAgentTest {

    private final VerdictRegistry registry = new VerdictRegistryConfiguration().verdictRegistry();
    private final ModerationPromptBuilder promptBuilder = new ModerationPromptBuilder(registry);

    @Test
    void returnsAllowByDefault() {
        AgentResponse response = new MockAgent().assess(promptFor(CheckFixtures.survey()));

        assertThat(response.verdict()).isEqualTo("ALLOW");
        assertThat(response.riskFlags()).isEmpty();
    }

    @Test
    void returnsReviewByMarker() {
        AgentResponse response = new MockAgent().assess(promptFor(
                CheckFixtures.withTitle(CheckFixtures.survey(), "Опрос [MOCK:REVIEW]")));

        assertThat(response.verdict()).isEqualTo("REVIEW");
        assertThat(response.organizerComment()).isNotBlank();
        assertThat(response.riskFlags()).isNotEmpty();
    }

    @Test
    void returnsDenyByMarkerCaseInsensitively() {
        AgentResponse response = new MockAgent().assess(promptFor(
                CheckFixtures.withTitle(CheckFixtures.survey(), "Опрос [mock:deny]")));

        assertThat(response.verdict()).isEqualTo("DENY");
    }

    @Test
    void markerOverridesConfiguredDefaultVerdict() {
        AgentResponse response = new MockAgent("REVIEW").assess(promptFor(
                CheckFixtures.withTitle(CheckFixtures.survey(), "Опрос [MOCK:ALLOW]")));

        assertThat(response.verdict()).isEqualTo("ALLOW");
    }

    @Test
    void canUseConfiguredDefaultVerdict() {
        AgentResponse response = new MockAgent("REVIEW").assess(promptFor(CheckFixtures.survey()));

        assertThat(response.verdict()).isEqualTo("REVIEW");
    }

    @Test
    void throwsUnavailableByMarker() {
        assertThatThrownBy(() -> new MockAgent().assess(promptFor(
                CheckFixtures.withDescription(CheckFixtures.survey(), "Текст [MOCK:ERROR]"))))
                .isInstanceOfSatisfying(ModerationAgentException.class,
                        exception -> assertThat(exception.reason())
                                .isEqualTo(ModerationAgentException.Reason.UNAVAILABLE));
    }

    @Test
    void throwsTimeoutByMarker() {
        assertThatThrownBy(() -> new MockAgent().assess(promptFor(
                CheckFixtures.withDescription(CheckFixtures.survey(), "Текст [MOCK:TIMEOUT]"))))
                .isInstanceOfSatisfying(ModerationAgentException.class,
                        exception -> assertThat(exception.reason())
                                .isEqualTo(ModerationAgentException.Reason.TIMEOUT));
    }

    @Test
    void returnsInvalidResponseThatValidatorConvertsToReview() {
        AgentResponse response = new MockAgent().assess(promptFor(
                CheckFixtures.withDescription(CheckFixtures.survey(), "Текст [MOCK:INVALID]")));
        AgentAssessment assessment = new AgentResponseValidator(registry).validate(response);

        assertThat(response.verdict()).isEqualTo("INVALID_RESPONSE");
        assertThat(assessment.fallbackUsed()).isTrue();
        assertThat(assessment.verdict()).isEqualTo("REVIEW");
        assertThat(assessment.riskFlags().get(0).code()).isEqualTo("invalid_llm_output");
    }

    private ModerationPrompt promptFor(CheckVersion version) {
        return promptBuilder.build(version, List.of(CheckResult.pass("required_fields")));
    }
}
