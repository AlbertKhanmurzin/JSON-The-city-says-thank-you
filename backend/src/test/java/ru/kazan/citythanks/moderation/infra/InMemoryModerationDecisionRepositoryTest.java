package ru.kazan.citythanks.moderation.infra;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryModerationDecisionRepositoryTest {

    private final InMemoryModerationDecisionRepository repository = new InMemoryModerationDecisionRepository();

    @Test
    void appendsDecisionsAndReturnsLastOneAsActive() {
        ModerationDecision review = decision("dec-1", 1, "REVIEW");
        ModerationDecision allow = decision("dec-2", 1, "ALLOW");
        ModerationDecision nextVersion = decision("dec-3", 2, "DENY");

        repository.append(review);
        repository.append(allow);
        repository.append(nextVersion);

        assertThat(repository.findActive("evt-1", 1)).contains(allow);
        assertThat(repository.findActive("evt-1", 2)).contains(nextVersion);
        assertThat(repository.findByEventIdAndVersion("evt-1", 1))
                .containsExactly(review, allow);
        assertThat(repository.findByEventId("evt-1"))
                .containsExactly(review, allow, nextVersion);
    }

    private static ModerationDecision decision(String id, int version, String verdict) {
        return new ModerationDecision(
                id,
                "evt-1",
                version,
                verdict,
                DecisionSource.MODERATOR,
                "summary",
                "reasoning",
                List.of(),
                null,
                List.of(),
                null,
                null,
                Map.of(),
                "moderator",
                Instant.parse("2026-05-10T12:00:00Z")
        );
    }
}
