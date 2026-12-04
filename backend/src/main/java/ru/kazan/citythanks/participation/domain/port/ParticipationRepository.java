package ru.kazan.citythanks.participation.domain.port;

import ru.kazan.citythanks.participation.domain.DuplicateParticipationException;
import ru.kazan.citythanks.participation.domain.Participation;

import java.util.List;
import java.util.Optional;

public interface ParticipationRepository {

    /**
     * Создаёт участие, если пары (eventId, userId) ещё нет. Иначе DuplicateParticipationException.
     */
    Participation create(Participation participation) throws DuplicateParticipationException;

    Optional<Participation> findByEventIdAndUserId(String eventId, String userId);

    List<Participation> findByEventId(String eventId);

    List<Participation> findByUserId(String userId);
}
