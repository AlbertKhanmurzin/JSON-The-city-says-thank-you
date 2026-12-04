package ru.kazan.citythanks.event.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.event.domain.Event;
import ru.kazan.citythanks.event.domain.EventVersion;
import ru.kazan.citythanks.event.domain.port.EventRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;

@Repository
public class InMemoryEventRepository implements EventRepository {

    private final Map<String, Event> events = new ConcurrentHashMap<>();
    private final Map<String, ConcurrentSkipListMap<Integer, EventVersion>> versions = new ConcurrentHashMap<>();

    @Override
    public synchronized Event create(Event event, EventVersion firstVersion) {
        if (!event.id().equals(firstVersion.eventId()) || event.currentVersion() != firstVersion.version()) {
            throw new IllegalArgumentException("Первая версия не соответствует мероприятию");
        }
        if (events.putIfAbsent(event.id(), event) != null) {
            throw new IllegalStateException("Мероприятие уже существует: " + event.id());
        }
        ConcurrentSkipListMap<Integer, EventVersion> eventVersions = new ConcurrentSkipListMap<>();
        eventVersions.put(firstVersion.version(), firstVersion);
        versions.put(event.id(), eventVersions);
        return event;
    }

    @Override
    public Optional<Event> findById(String eventId) {
        return Optional.ofNullable(events.get(eventId));
    }

    @Override
    public synchronized Event update(Event event, EventVersion newVersion) {
        Event existing = events.get(event.id());
        if (existing == null) {
            throw new IllegalStateException("Мероприятие не найдено: " + event.id());
        }
        if (!existing.organizerId().equals(event.organizerId())) {
            throw new IllegalStateException("Нельзя сменить организатора мероприятия");
        }
        if (!event.id().equals(newVersion.eventId())
                || newVersion.version() != existing.currentVersion() + 1) {
            throw new IllegalArgumentException("Версия не является следующей для мероприятия");
        }
        ConcurrentSkipListMap<Integer, EventVersion> eventVersions =
                versions.computeIfAbsent(event.id(), key -> new ConcurrentSkipListMap<>());
        if (eventVersions.putIfAbsent(newVersion.version(), newVersion) != null) {
            throw new IllegalStateException("Версия уже существует: " + newVersion.version());
        }
        events.put(event.id(), event);
        return event;
    }

    @Override
    public Optional<EventVersion> findVersion(String eventId, int version) {
        ConcurrentSkipListMap<Integer, EventVersion> eventVersions = versions.get(eventId);
        if (eventVersions == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(eventVersions.get(version));
    }

    @Override
    public List<Event> findByOrganizerId(String organizerId) {
        return events.values().stream()
                .filter(event -> event.organizerId().equals(organizerId))
                .sorted(InMemoryEventRepository::compareEvents)
                .toList();
    }

    @Override
    public List<Event> findAll() {
        return events.values().stream()
                .sorted(InMemoryEventRepository::compareEvents)
                .toList();
    }

    @Override
    public synchronized Event updateModeratorSeenVersion(String eventId, int version) {
        Event existing = events.get(eventId);
        if (existing == null) {
            throw new IllegalStateException("Мероприятие не найдено: " + eventId);
        }
        Event updated = existing.withModeratorSeenVersion(version);
        events.put(eventId, updated);
        return updated;
    }

    private static int compareEvents(Event left, Event right) {
        int byCreatedAt = left.createdAt().compareTo(right.createdAt());
        return byCreatedAt != 0 ? byCreatedAt : left.id().compareTo(right.id());
    }

    @Override
    public List<EventVersion> findVersions(String eventId) {
        ConcurrentSkipListMap<Integer, EventVersion> eventVersions = versions.get(eventId);
        if (eventVersions == null) {
            return List.of();
        }
        return List.copyOf(eventVersions.values());
    }
}
