package ru.kazan.citythanks.moderation.domain.port;

import ru.kazan.citythanks.moderation.domain.ModerationDecision;

import java.util.List;
import java.util.Optional;

public interface ModerationDecisionRepository {

    ModerationDecision append(ModerationDecision decision);

    Optional<ModerationDecision> findActive(String eventId, int eventVersion);

    List<ModerationDecision> findByEventId(String eventId);

    List<ModerationDecision> findByEventIdAndVersion(String eventId, int eventVersion);
}
