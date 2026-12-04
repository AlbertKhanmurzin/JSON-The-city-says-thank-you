package ru.kazan.citythanks.event.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.shared.error.ApiException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Каталог жителя: только опубликованные модератором и ещё не завершённые мероприятия.
 */
@Service
public class CatalogService {

    private static final String QR = "QR";
    private static final String SURVEY = "SURVEY";
    private static final String REGISTERED = "REGISTERED";
    private static final String CHECKED_IN = "CHECKED_IN";
    private static final Duration WALK_IN_MARGIN = Duration.ofMinutes(30);

    private final EventApi eventApi;
    private final ModerationApi moderationApi;
    private final ParticipationApi participationApi;
    private final Clock clock;

    public CatalogService(
            EventApi eventApi,
            ModerationApi moderationApi,
            ParticipationApi participationApi,
            Clock clock
    ) {
        this.eventApi = eventApi;
        this.moderationApi = moderationApi;
        this.participationApi = participationApi;
        this.clock = clock;
    }

    public List<CatalogEventView> list(String userId) {
        Instant now = clock.instant();
        return eventApi.findAll().stream()
                .map(event -> visibleSnapshot(event, now))
                .flatMap(Optional::stream)
                .sorted(Comparator
                        .comparing((VisibleEvent visible) -> visible.version().startsAt())
                        .thenComparing(visible -> visible.event().id()))
                .map(visible -> toView(visible, userId, now))
                .toList();
    }

    public CatalogEventView get(String eventId, String userId) {
        Instant now = clock.instant();
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        VisibleEvent visible = visibleSnapshot(event, now)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        return toView(visible, userId, now);
    }

    private Optional<VisibleEvent> visibleSnapshot(EventView event, Instant now) {
        Optional<EventVersionView> version = eventApi.findVersion(event.id(), event.currentVersion());
        if (version.isEmpty()) {
            return Optional.empty();
        }
        EventVersionView currentVersion = version.get();
        if (currentVersion.endsAt().isBefore(now)) {
            return Optional.empty();
        }
        if (moderationApi.getInfo(event.id(), event.currentVersion()).status() != ModerationStatus.PUBLISHED) {
            return Optional.empty();
        }
        return Optional.of(new VisibleEvent(event, currentVersion));
    }

    private CatalogEventView toView(VisibleEvent visible, String userId, Instant now) {
        EventVersionView version = visible.version();
        String verificationType = version.verificationType();
        boolean qr = QR.equals(verificationType);
        boolean survey = SURVEY.equals(verificationType);

        String registrationStatus = participationApi.registrationStatus(version.eventId(), userId)
                .orElse(null);
        String participationStatus = participationApi.participationStatus(version.eventId(), userId)
                .orElse(null);
        boolean participated = participationStatus != null;
        boolean activeRegistration = REGISTERED.equals(registrationStatus)
                || CHECKED_IN.equals(registrationStatus);

        Integer slotsTotal = qr ? version.slots() : null;
        Integer slotsAvailable = qr
                ? Math.max(0, version.slots() - participationApi.countRegistrations(version.eventId()))
                : null;
        boolean hasFreeSlots = qr && slotsAvailable != null && slotsAvailable > 0;

        boolean upcoming = now.isBefore(version.startsAt());
        boolean withinWindow = !upcoming && !now.isAfter(version.endsAt());
        boolean registrationOpen = qr
                && upcoming
                && !participated
                && !activeRegistration
                && hasFreeSlots;
        boolean participationOpen = withinWindow && !participated;
        boolean walkInOpen = qr
                && withinWindow
                && !participated
                && !activeRegistration
                && hasFreeSlots
                && !now.isAfter(version.endsAt().minus(WALK_IN_MARGIN));

        return new CatalogEventView(
                version.eventId(),
                version.version(),
                version.title(),
                version.description(),
                version.imageUrl(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                verificationType,
                upcoming ? "UPCOMING" : "ACTIVE",
                slotsTotal,
                slotsAvailable,
                registrationOpen,
                participationOpen,
                walkInOpen,
                registrationStatus,
                participationStatus,
                survey ? toQuestions(version) : null
        );
    }

    private static List<CatalogEventView.SurveyQuestionData> toQuestions(EventVersionView version) {
        return version.surveyQuestions().stream()
                .map(question -> new CatalogEventView.SurveyQuestionData(
                        question.id(),
                        question.text(),
                        question.type(),
                        question.required(),
                        question.options().stream()
                                .map(option -> new CatalogEventView.SurveyOptionData(
                                        option.id(), option.text()))
                                .toList()
                ))
                .toList();
    }

    private record VisibleEvent(EventView event, EventVersionView version) {
    }
}
