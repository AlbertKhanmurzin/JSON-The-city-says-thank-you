package ru.kazan.citythanks.event.api;

import java.util.List;
import java.util.Optional;

public interface EventApi {

    Optional<EventView> findEvent(String eventId);

    Optional<EventVersionView> findVersion(String eventId, int version);

    List<EventVersionView> findVersions(String eventId);

    List<EventView> findByOrganizer(String organizerId);

    List<EventView> findAll();

    EventView markModeratorSeen(String eventId, int version);
}
