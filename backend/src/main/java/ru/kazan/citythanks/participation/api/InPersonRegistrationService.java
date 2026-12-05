package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.participation.domain.Registration;
import ru.kazan.citythanks.participation.domain.RegistrationStatus;
import ru.kazan.citythanks.participation.domain.VerificationKind;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;
import ru.kazan.citythanks.participation.domain.port.RegistrationRepository;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Предрегистрация на очные мероприятия QR и SECRET_WORD и отмена записи.
 */
@Service
public class InPersonRegistrationService {

    private static final Duration REGISTRATION_WINDOW_AFTER_START = Duration.ofHours(1);

    private final EventApi eventApi;
    private final ModerationApi moderationApi;
    private final RegistrationRepository registrationRepository;
    private final ParticipationRepository participationRepository;
    private final RegistrationIdSequence registrationIdSequence;
    private final Clock clock;

    public InPersonRegistrationService(
            EventApi eventApi,
            ModerationApi moderationApi,
            RegistrationRepository registrationRepository,
            ParticipationRepository participationRepository,
            RegistrationIdSequence registrationIdSequence,
            Clock clock
    ) {
        this.eventApi = eventApi;
        this.moderationApi = moderationApi;
        this.registrationRepository = registrationRepository;
        this.participationRepository = participationRepository;
        this.registrationIdSequence = registrationIdSequence;
        this.clock = clock;
    }

    public synchronized RegistrationResult register(String eventId, String userId) {
        EventVersionView version = requirePublishedInPersonVersion(eventId);
        Instant now = clock.instant();
        if (!isRegistrationOpen(version, now)) {
            throw new ApiException(ErrorCode.WINDOW_CLOSED, "Запись на мероприятие закрыта");
        }
        if (participationRepository.findByEventIdAndUserId(eventId, userId).isPresent()) {
            throw new ApiException(ErrorCode.ALREADY_PARTICIPATED, "Участие уже подтверждено");
        }

        Registration existing = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .orElse(null);
        if (existing != null && existing.status() == RegistrationStatus.REGISTERED) {
            throw new ApiException(ErrorCode.CONFLICT, "Вы уже записаны на мероприятие");
        }
        if (existing != null && existing.status() == RegistrationStatus.CHECKED_IN) {
            throw new ApiException(ErrorCode.ALREADY_PARTICIPATED, "Участие уже подтверждено");
        }
        if (activeRegistrations(eventId) >= version.slots()) {
            throw new ApiException(ErrorCode.NO_SLOTS, "Свободных мест нет");
        }

        Registration registration = existing == null
                ? Registration.registered(registrationIdSequence.next(), eventId, userId, now)
                : existing.registeredAgain();
        registrationRepository.save(registration);
        return new RegistrationResult(registration.id(), registration.status().name());
    }

    public synchronized RegistrationResult cancel(String eventId, String userId) {
        EventVersionView version = requireInPersonVersion(eventId);
        Instant now = clock.instant();
        if (!isRegistrationOpen(version, now)) {
            throw new ApiException(ErrorCode.WINDOW_CLOSED, "Запись на мероприятие закрыта");
        }

        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .filter(existing -> existing.status() == RegistrationStatus.REGISTERED)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_REGISTERED, "Активная запись не найдена"));
        Registration cancelled = registration.cancelled(now);
        registrationRepository.save(cancelled);
        return new RegistrationResult(cancelled.id(), cancelled.status().name());
    }

    private static boolean isRegistrationOpen(EventVersionView version, Instant now) {
        Instant deadline = version.startsAt().plus(REGISTRATION_WINDOW_AFTER_START);
        if (deadline.isAfter(version.endsAt())) {
            deadline = version.endsAt();
        }
        return !now.isAfter(deadline);
    }

    private EventVersionView requirePublishedInPersonVersion(String eventId) {
        EventVersionView version = requireInPersonVersion(eventId);
        if (moderationApi.getInfo(eventId, version.version()).status() != ModerationStatus.PUBLISHED) {
            throw ApiException.notFound("Мероприятие не найдено");
        }
        return version;
    }

    private EventVersionView requireInPersonVersion(String eventId) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        EventVersionView version = eventApi.findVersion(eventId, event.currentVersion())
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        if (!isInPerson(version.verificationType())) {
            throw new ApiException(ErrorCode.CONFLICT, "Мероприятие не поддерживает запись");
        }
        return version;
    }

    private static boolean isInPerson(String verificationType) {
        return VerificationKind.QR.name().equals(verificationType)
                || VerificationKind.SECRET_WORD.name().equals(verificationType);
    }

    private int activeRegistrations(String eventId) {
        List<Registration> registrations = registrationRepository.findByEventId(eventId);
        return (int) registrations.stream().filter(Registration::isActive).count();
    }
}
