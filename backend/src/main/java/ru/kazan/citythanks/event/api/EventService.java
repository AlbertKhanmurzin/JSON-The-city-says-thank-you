package ru.kazan.citythanks.event.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.domain.Event;
import ru.kazan.citythanks.event.domain.EventVersion;
import ru.kazan.citythanks.event.domain.EventVersionDraft;
import ru.kazan.citythanks.event.domain.VerificationType;
import ru.kazan.citythanks.event.domain.port.EventRepository;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationInfo;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class EventService {

    private static final List<String> LOCKED_WHEN_PARTICIPATED = List.of(
            "points",
            "verificationType",
            "surveyQuestions",
            "slots",
            "secretWord"
    );
    private static final Set<ModerationStatus> EDITABLE_STATUSES = Set.of(
            ModerationStatus.PENDING_MODERATION,
            ModerationStatus.PUBLISHED,
            ModerationStatus.NEEDS_REVISION
    );

    private final EventRepository eventRepository;
    private final ModerationApi moderationApi;
    private final ParticipationApi participationApi;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public EventService(
            EventRepository eventRepository,
            ModerationApi moderationApi,
            ParticipationApi participationApi,
            Clock clock
    ) {
        this.eventRepository = eventRepository;
        this.moderationApi = moderationApi;
        this.participationApi = participationApi;
        this.clock = clock;
    }

    public synchronized OwnedEvent createEvent(EventVersionDraft draft, String organizerId) {
        Instant now = clock.instant();
        String eventId = "evt-" + sequence.incrementAndGet();
        EventVersion firstVersion;
        try {
            firstVersion = draft.toVersion(eventId, 1, now, organizerId);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, exception.getMessage());
        }
        Event event = Event.created(eventId, organizerId, now);
        eventRepository.create(event, firstVersion);
        return new OwnedEvent(event, List.of(firstVersion));
    }

    public synchronized EditResult editEvent(String eventId, String organizerId, EventVersionDraft draft) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        if (!event.organizerId().equals(organizerId)) {
            throw ApiException.forbidden("Нет доступа к мероприятию");
        }

        EventVersion currentVersion = requireVersion(eventId, event.currentVersion());
        Instant now = clock.instant();
        if (!currentVersion.endsAt().isAfter(now)) {
            throw new ApiException(ErrorCode.CONFLICT, "Завершённое мероприятие нельзя редактировать");
        }

        ModerationInfo moderation = moderationApi.getInfo(eventId, event.currentVersion());
        if (moderation.status() == ModerationStatus.CHECKING) {
            throw new ApiException(ErrorCode.EVENT_CHECKING, "Мероприятие проверяется, редактирование недоступно");
        }
        if (!EDITABLE_STATUSES.contains(moderation.status())) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    "Отклонённое мероприятие нельзя редактировать"
            );
        }

        boolean hasParticipations = participationApi.hasParticipations(eventId);
        List<String> lockedFields = hasParticipations ? LOCKED_WHEN_PARTICIPATED : List.of();
        if (hasParticipations) {
            List<String> changedLockedFields = changedLockedFields(currentVersion, draft);
            if (!changedLockedFields.isEmpty()) {
                throw new ApiException(
                        ErrorCode.FIELD_LOCKED,
                        "Поля заблокированы, потому что по мероприятию уже есть участия",
                        Map.of("lockedFields", changedLockedFields)
                );
            }
        }

        boolean startsAtChanged = !Objects.equals(currentVersion.startsAt(), draft.startsAt());
        boolean endsAtChanged = !Objects.equals(currentVersion.endsAt(), draft.endsAt());
        if (!currentVersion.startsAt().isAfter(now) && startsAtChanged) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    "Начавшееся мероприятие нельзя переносить по дате начала"
            );
        }
        List<String> warnings = new ArrayList<>();
        if ((currentVersion.verificationType() == VerificationType.QR
                || currentVersion.verificationType() == VerificationType.SECRET_WORD)
                && participationApi.hasRegistrations(eventId)
                && (startsAtChanged || endsAtChanged)) {
            warnings.add("Даты мероприятия изменены: существующие записи сохранены");
        }

        int nextVersionNumber = currentVersion.version() + 1;
        EventVersion nextVersion;
        try {
            nextVersion = draft.toVersion(eventId, nextVersionNumber, now, organizerId);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, exception.getMessage());
        }

        Event updatedEvent = event.withCurrentVersion(nextVersionNumber);
        eventRepository.update(updatedEvent, nextVersion);
        ModerationInfo newModeration = moderationApi.startModeration(eventId, nextVersionNumber);
        return new EditResult(
                updatedEvent,
                nextVersion,
                List.copyOf(warnings),
                lockedFields,
                newModeration
        );
    }

    public List<Event> findByOrganizer(String organizerId) {
        return eventRepository.findByOrganizerId(organizerId);
    }

    public EventVersion requireVersion(String eventId, int version) {
        return eventRepository.findVersion(eventId, version)
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
    }

    public OwnedEvent getOwnedEvent(String eventId, String organizerId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        if (!event.organizerId().equals(organizerId)) {
            throw ApiException.forbidden("Нет доступа к мероприятию");
        }
        return new OwnedEvent(event, eventRepository.findVersions(eventId));
    }

    public List<String> lockedFields(String eventId) {
        return participationApi.hasParticipations(eventId) ? LOCKED_WHEN_PARTICIPATED : List.of();
    }

    private static List<String> changedLockedFields(EventVersion current, EventVersionDraft draft) {
        List<String> changed = new ArrayList<>();
        if (draft.points() == null || draft.points() != current.points()) {
            changed.add("points");
        }
        if (draft.verificationType() != current.verificationType()) {
            changed.add("verificationType");
        }
        if (!Objects.equals(current.surveyQuestions(), draft.surveyQuestions())) {
            changed.add("surveyQuestions");
        }
        if (!Objects.equals(current.slots(), draft.slots())) {
            changed.add("slots");
        }
        if (!Objects.equals(current.secretWord(), normalizeSecretWord(draft.secretWord()))) {
            changed.add("secretWord");
        }
        return changed;
    }

    private static String normalizeSecretWord(String secretWord) {
        if (secretWord == null) {
            return null;
        }
        String trimmed = secretWord.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record OwnedEvent(Event event, List<EventVersion> versions) {

        public OwnedEvent {
            versions = List.copyOf(versions);
        }

        public EventVersion currentVersion() {
            return versions.stream()
                    .filter(version -> version.version() == event.currentVersion())
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Текущая версия мероприятия не найдена"));
        }
    }

    public record EditResult(
            Event event,
            EventVersion version,
            List<String> warnings,
            List<String> lockedFields,
            ModerationInfo moderation
    ) {

        public EditResult {
            warnings = List.copyOf(warnings);
            lockedFields = List.copyOf(lockedFields);
        }
    }
}
