package ru.kazan.citythanks.event.domain.port;

import ru.kazan.citythanks.event.domain.Event;
import ru.kazan.citythanks.event.domain.EventVersion;

import java.util.List;
import java.util.Optional;

public interface EventRepository {

    Event create(Event event, EventVersion firstVersion);

    Event update(Event event, EventVersion newVersion);

    Event updateModeratorSeenVersion(String eventId, int version);

    List<Event> findAll();

    Optional<Event> findById(String eventId);

    Optional<EventVersion> findVersion(String eventId, int version);

    List<Event> findByOrganizerId(String organizerId);

    List<EventVersion> findVersions(String eventId);
}
