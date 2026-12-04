package ru.kazan.citythanks.moderation.web;

import ru.kazan.citythanks.moderation.api.ModeratorDecisionCommand;
import ru.kazan.citythanks.moderation.domain.PointsPolicy;

public record ModerationDecisionRequest(
        Integer expectedVersion,
        String verdict,
        String reason,
        String organizerComment,
        PointsPolicy pointsPolicy
) {

    ModeratorDecisionCommand toCommand() {
        return new ModeratorDecisionCommand(
                expectedVersion,
                verdict,
                reason,
                organizerComment,
                pointsPolicy
        );
    }
}
