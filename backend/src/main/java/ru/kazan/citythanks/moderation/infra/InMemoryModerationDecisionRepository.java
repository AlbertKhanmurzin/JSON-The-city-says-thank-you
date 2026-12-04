package ru.kazan.citythanks.moderation.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.moderation.domain.port.ModerationDecisionRepository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class InMemoryModerationDecisionRepository implements ModerationDecisionRepository {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<ModerationDecision>> decisionsByEvent =
            new ConcurrentHashMap<>();

    @Override
    public ModerationDecision append(ModerationDecision decision) {
        decisionsByEvent
                .computeIfAbsent(decision.eventId(), eventId -> new CopyOnWriteArrayList<>())
                .add(decision);
        return decision;
    }

    @Override
    public Optional<ModerationDecision> findActive(String eventId, int eventVersion) {
        List<ModerationDecision> decisions = decisionsByEvent.get(eventId);
        if (decisions == null) {
            return Optional.empty();
        }
        for (int index = decisions.size() - 1; index >= 0; index--) {
            ModerationDecision decision = decisions.get(index);
            if (decision.eventVersion() == eventVersion) {
                return Optional.of(decision);
            }
        }
        return Optional.empty();
    }

    @Override
    public List<ModerationDecision> findByEventId(String eventId) {
        List<ModerationDecision> decisions = decisionsByEvent.get(eventId);
        return decisions == null ? List.of() : List.copyOf(decisions);
    }

    @Override
    public List<ModerationDecision> findByEventIdAndVersion(String eventId, int eventVersion) {
        return findByEventId(eventId).stream()
                .filter(decision -> decision.eventVersion() == eventVersion)
                .toList();
    }
}
