package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.participation.domain.QrToken;
import ru.kazan.citythanks.participation.domain.Registration;
import ru.kazan.citythanks.participation.domain.RegistrationStatus;
import ru.kazan.citythanks.participation.domain.VerificationKind;
import ru.kazan.citythanks.participation.domain.confirmation.ConfirmationContext;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandler;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandlerRegistry;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationRequest;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;
import ru.kazan.citythanks.participation.domain.port.QrTokenRepository;
import ru.kazan.citythanks.participation.domain.port.RegistrationRepository;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Сканирование QR: подтверждение по записи или walk-in с проверкой окна и слотов.
 */
@Service
public class QrCheckInService {

    private static final Duration WALK_IN_MARGIN = Duration.ofMinutes(30);

    private final EventApi eventApi;
    private final ModerationApi moderationApi;
    private final QrTokenRepository qrTokenRepository;
    private final RegistrationRepository registrationRepository;
    private final ParticipationRepository participationRepository;
    private final ParticipationHandlerRegistry handlerRegistry;
    private final ParticipationRecorder participationRecorder;
    private final RegistrationIdSequence registrationIdSequence;
    private final Clock clock;

    public QrCheckInService(
            EventApi eventApi,
            ModerationApi moderationApi,
            QrTokenRepository qrTokenRepository,
            RegistrationRepository registrationRepository,
            ParticipationRepository participationRepository,
            ParticipationHandlerRegistry handlerRegistry,
            ParticipationRecorder participationRecorder,
            RegistrationIdSequence registrationIdSequence,
            Clock clock
    ) {
        this.eventApi = eventApi;
        this.moderationApi = moderationApi;
        this.qrTokenRepository = qrTokenRepository;
        this.registrationRepository = registrationRepository;
        this.participationRepository = participationRepository;
        this.handlerRegistry = handlerRegistry;
        this.participationRecorder = participationRecorder;
        this.registrationIdSequence = registrationIdSequence;
        this.clock = clock;
    }

    public synchronized CheckInResult checkIn(String userId, String token) {
        QrToken qrToken = requireActiveToken(token);
        EventView event = eventApi.findEvent(qrToken.eventId())
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        EventVersionView version = eventApi.findVersion(event.id(), event.currentVersion())
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        if (moderationApi.getInfo(event.id(), event.currentVersion()).status() != ModerationStatus.PUBLISHED) {
            throw ApiException.notFound("Мероприятие не найдено");
        }
        if (!VerificationKind.QR.name().equals(version.verificationType())) {
            throw new ApiException(ErrorCode.CONFLICT, "Мероприятие не является QR-мероприятием");
        }

        Instant now = clock.instant();
        if (now.isBefore(version.startsAt()) || now.isAfter(version.endsAt())) {
            throw new ApiException(ErrorCode.WINDOW_CLOSED, "Окно участия закрыто");
        }
        if (participationRepository.findByEventIdAndUserId(event.id(), userId).isPresent()) {
            throw new ApiException(ErrorCode.ALREADY_PARTICIPATED, "Участие уже подтверждено");
        }

        Registration existing = registrationRepository
                .findByEventIdAndUserId(event.id(), userId)
                .orElse(null);
        boolean walkIn = existing == null || existing.status() != RegistrationStatus.REGISTERED;
        if (walkIn) {
            if (now.isAfter(version.endsAt().minus(WALK_IN_MARGIN))) {
                throw new ApiException(ErrorCode.WALK_IN_CLOSED, "Запись закрыта");
            }
            if (activeRegistrations(event.id()) >= version.slots()) {
                throw new ApiException(ErrorCode.NO_SLOTS, "Свободных мест нет");
            }
        }

        ParticipationHandler handler = handlerRegistry.find(VerificationKind.QR)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.CONFLICT,
                        "Подтверждение этого типа мероприятия недоступно"
                ));
        handler.confirm(
                new ConfirmationContext(event.id(), version.version(), List.of(), null),
                ParticipationRequest.qr(token)
        );

        Instant checkedInAt = now;
        Registration registration = existing == null
                ? new Registration(
                        registrationIdSequence.next(),
                        event.id(),
                        userId,
                        RegistrationStatus.CHECKED_IN,
                        now,
                        null,
                        checkedInAt
                )
                : existing.checkedIn(checkedInAt);
        registrationRepository.save(registration);

        ParticipationResult participation = participationRecorder.record(version, userId, List.of());
        return new CheckInResult(
                participation.participationId(),
                participation.status(),
                walkIn,
                participation.pointsAccrued(),
                participation.newBalance()
        );
    }

    private QrToken requireActiveToken(String token) {
        if (token == null || token.isBlank()) {
            throw new ApiException(ErrorCode.QR_TOKEN_INVALID, "QR-токен недействителен");
        }
        return qrTokenRepository.findByToken(token.trim())
                .filter(QrToken::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.QR_TOKEN_INVALID, "QR-токен недействителен"));
    }

    private int activeRegistrations(String eventId) {
        return (int) registrationRepository.findByEventId(eventId).stream()
                .filter(Registration::isActive)
                .count();
    }
}
