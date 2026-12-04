package ru.kazan.citythanks.event.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.domain.Event;
import ru.kazan.citythanks.event.domain.EventVersion;
import ru.kazan.citythanks.event.domain.SurveyQuestion;
import ru.kazan.citythanks.event.domain.port.EventRepository;
import ru.kazan.citythanks.shared.error.ApiException;

import java.util.List;
import java.util.Optional;

@Service
public class EventQueryService implements EventApi {

    private final EventRepository eventRepository;

    public EventQueryService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Override
    public Optional<EventView> findEvent(String eventId) {
        return eventRepository.findById(eventId).map(EventQueryService::toView);
    }

    @Override
    public Optional<EventVersionView> findVersion(String eventId, int version) {
        return eventRepository.findVersion(eventId, version).map(EventQueryService::toView);
    }

    @Override
    public List<EventVersionView> findVersions(String eventId) {
        return eventRepository.findVersions(eventId).stream()
                .map(EventQueryService::toView)
                .toList();
    }

    @Override
    public List<EventView> findByOrganizer(String organizerId) {
        return eventRepository.findByOrganizerId(organizerId).stream()
                .map(EventQueryService::toView)
                .toList();
    }

    @Override
    public List<EventView> findAll() {
        return eventRepository.findAll().stream()
                .map(EventQueryService::toView)
                .toList();
    }

    @Override
    public EventView markModeratorSeen(String eventId, int version) {
        try {
            return toView(eventRepository.updateModeratorSeenVersion(eventId, version));
        } catch (IllegalStateException exception) {
            throw ApiException.notFound("Мероприятие не найдено");
        }
    }

    private static EventView toView(Event event) {
        return new EventView(
                event.id(),
                event.organizerId(),
                event.createdAt(),
                event.currentVersion(),
                event.moderatorSeenVersion()
        );
    }

    private static EventVersionView toView(EventVersion version) {
        return new EventVersionView(
                version.eventId(),
                version.version(),
                version.createdAt(),
                version.createdBy(),
                version.title(),
                version.description(),
                version.imageUrl(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                version.verificationType().name(),
                version.surveyQuestions() == null ? null : version.surveyQuestions().stream()
                        .map(EventQueryService::toView)
                        .toList(),
                version.slots(),
                version.secretWord()
        );
    }

    private static EventVersionView.SurveyQuestionView toView(SurveyQuestion question) {
        return new EventVersionView.SurveyQuestionView(
                question.id(),
                question.text(),
                question.type().name(),
                question.options().stream()
                        .map(option -> new EventVersionView.SurveyOptionView(option.id(), option.text()))
                        .toList(),
                question.required()
        );
    }
}
