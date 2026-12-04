package ru.kazan.citythanks.moderation.domain.verdict;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.infra.VerdictRegistryConfiguration;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VerdictRegistryTest {

    @Test
    void defaultVerdictsHaveEffectsFromSpecification() {
        VerdictRegistry registry = new VerdictRegistryConfiguration().verdictRegistry();

        VerdictDefinition allow = registry.require("ALLOW");
        assertThat(allow.publishes()).isTrue();
        assertThat(allow.needsModeratorAttention()).isFalse();
        assertThat(allow.showOrganizerComment()).isFalse();
        assertThat(allow.assignableByModerator()).isTrue();

        VerdictDefinition deny = registry.require("DENY");
        assertThat(deny.publishes()).isFalse();
        assertThat(deny.needsModeratorAttention()).isFalse();
        assertThat(deny.showOrganizerComment()).isTrue();
        assertThat(deny.assignableByModerator()).isTrue();

        VerdictDefinition review = registry.require("REVIEW");
        assertThat(review.publishes()).isFalse();
        assertThat(review.needsModeratorAttention()).isTrue();
        assertThat(review.showOrganizerComment()).isTrue();
        assertThat(review.requiresOrganizerComment()).isTrue();
        assertThat(registry.fallbackDefinition().code()).isEqualTo("REVIEW");
    }

    @Test
    void supportsAddingNewVerdictWithoutChangingBranchingCode() {
        List<VerdictDefinition> definitions = new ArrayList<>(
                new VerdictRegistryConfiguration().verdictRegistry().definitions());
        definitions.add(new VerdictDefinition(
                "ESCALATE",
                "Мероприятие требует проверки руководителем.",
                false,
                true,
                true,
                false
        ));

        VerdictRegistry registry = new VerdictRegistry(definitions);

        assertThat(registry.contains("ESCALATE")).isTrue();
        VerdictDefinition escalate = registry.require("ESCALATE");
        assertThat(escalate.publishes()).isFalse();
        assertThat(escalate.needsModeratorAttention()).isTrue();
        assertThat(escalate.assignableByModerator()).isFalse();
        assertThat(registry.fallbackDefinition().code()).isEqualTo("REVIEW");
    }

    @Test
    void rejectsDuplicateVerdictCodes() {
        List<VerdictDefinition> definitions = List.of(
                new VerdictDefinition("ALLOW", "Разрешить", true, false, false, true),
                new VerdictDefinition("ALLOW", "Ещё раз разрешить", true, false, false, true),
                new VerdictDefinition("REVIEW", "Проверить", false, true, true, true)
        );

        assertThatThrownBy(() -> new VerdictRegistry(definitions))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Дублирующийся код вердикта");
    }

    @Test
    void requiresAtLeastOneVerdictForManualReview() {
        List<VerdictDefinition> definitions = List.of(
                new VerdictDefinition("ALLOW", "Разрешить", true, false, false, true)
        );

        assertThatThrownBy(() -> new VerdictRegistry(definitions))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("needsModeratorAttention");
    }
}
