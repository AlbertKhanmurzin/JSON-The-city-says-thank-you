package ru.kazan.citythanks.moderation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.IdentityApi;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckMode;
import ru.kazan.citythanks.moderation.domain.CheckSurveyOption;
import ru.kazan.citythanks.moderation.domain.CheckSurveyQuestion;
import ru.kazan.citythanks.moderation.domain.CheckVersion;
import ru.kazan.citythanks.moderation.domain.QuestionKind;
import ru.kazan.citythanks.moderation.domain.VerificationKind;
import ru.kazan.citythanks.shared.error.ApiException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class CheckContextFactory {

    private static final Duration DAILY_WINDOW = Duration.ofHours(24);

    private final EventApi eventApi;
    private final IdentityApi identityApi;
    private final Clock clock;

    public CheckContextFactory(EventApi eventApi, IdentityApi identityApi, Clock clock) {
        this.eventApi = eventApi;
        this.identityApi = identityApi;
        this.clock = clock;
    }

    public CheckContext build(String eventId, int eventVersion) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        EventVersionView currentVersion = eventApi.findVersion(eventId, eventVersion)
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        CurrentUser organizer = identityApi.requireByLogin(event.organizerId());
        List<EventView> organizerEvents = eventApi.findByOrganizer(event.organizerId());
        Instant now = clock.instant();

        List<CheckVersion> organizerCurrentVersions = organizerEvents.stream()
                .map(organizerEvent -> eventApi.findVersion(organizerEvent.id(), organizerEvent.currentVersion()))
                .flatMap(Optional::stream)
                .map(this::toCheckVersion)
                .toList();
        int eventsCreatedInLast24Hours = (int) organizerEvents.stream()
                .filter(organizerEvent -> !organizerEvent.id().equals(eventId))
                .filter(organizerEvent -> !organizerEvent.createdAt().isBefore(now.minus(DAILY_WINDOW)))
                .count();
        CheckMode mode = eventVersion > 1 ? CheckMode.EDIT : CheckMode.CREATE;
        CheckVersion previousVersion = eventVersion > 1
                ? eventApi.findVersion(eventId, eventVersion - 1).map(this::toCheckVersion).orElse(null)
                : null;

        return new CheckContext(
                mode,
                now,
                toCheckVersion(currentVersion),
                previousVersion,
                organizerCurrentVersions,
                eventsCreatedInLast24Hours,
                organizer.maxPointsPerEvent(),
                organizer.maxEventsPerDay()
        );
    }

    private CheckVersion toCheckVersion(EventVersionView version) {
        return new CheckVersion(
                version.eventId(),
                version.version(),
                version.title(),
                version.description(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                VerificationKind.valueOf(version.verificationType()),
                version.surveyQuestions() == null ? null : version.surveyQuestions().stream()
                        .map(question -> new CheckSurveyQuestion(
                                question.id(),
                                question.text(),
                                QuestionKind.valueOf(question.type()),
                                question.options().stream()
                                        .map(option -> new CheckSurveyOption(option.id(), option.text()))
                                        .toList(),
                                question.required()
                        ))
                        .toList(),
                version.slots(),
                version.secretWord()
        );
    }
}
