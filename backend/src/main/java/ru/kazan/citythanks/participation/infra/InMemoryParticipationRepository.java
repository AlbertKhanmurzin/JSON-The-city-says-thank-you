package ru.kazan.citythanks.participation.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.participation.domain.DuplicateParticipationException;
import ru.kazan.citythanks.participation.domain.Participation;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class InMemoryParticipationRepository implements ParticipationRepository {

    private final Map<String, Participation> participationsByKey = new ConcurrentHashMap<>();
    private final List<Participation> participations = new CopyOnWriteArrayList<>();

    @Override
    public synchronized Participation create(Participation participation) {
        String key = key(participation.eventId(), participation.userId());
        if (participationsByKey.putIfAbsent(key, participation) != null) {
            throw new DuplicateParticipationException(participation.eventId(), participation.userId());
        }
        participations.add(participation);
        return participation;
    }

    @Override
    public Optional<Participation> findByEventIdAndUserId(String eventId, String userId) {
        return Optional.ofNullable(participationsByKey.get(key(eventId, userId)));
    }

    @Override
    public List<Participation> findByEventId(String eventId) {
        return participations.stream()
                .filter(participation -> participation.eventId().equals(eventId))
                .toList();
    }

    @Override
    public List<Participation> findByUserId(String userId) {
        return participations.stream()
                .filter(participation -> participation.userId().equals(userId))
                .toList();
    }

    private static String key(String eventId, String userId) {
        return eventId + ":" + userId;
    }
}
