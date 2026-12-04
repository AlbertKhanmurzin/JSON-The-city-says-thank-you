package ru.kazan.citythanks.moderation.api;

import ru.kazan.citythanks.moderation.domain.PointsPolicy;

public record ModeratorDecisionCommand(
        Integer expectedVersion,
        String verdict,
        String reason,
        String organizerComment,
        PointsPolicy pointsPolicy
) {
}
