package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.participation.domain.QrToken;
import ru.kazan.citythanks.participation.domain.VerificationKind;
import ru.kazan.citythanks.participation.domain.port.QrTokenRepository;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Генерация QR-токена организатором. Перегенерация отзывает предыдущий активный токен.
 */
@Service
public class QrTokenService {

    private final EventApi eventApi;
    private final QrTokenRepository qrTokenRepository;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public QrTokenService(EventApi eventApi, QrTokenRepository qrTokenRepository, Clock clock) {
        this.eventApi = eventApi;
        this.qrTokenRepository = qrTokenRepository;
        this.clock = clock;
    }

    public synchronized QrTokenResult generate(String eventId, String organizerId) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        if (!event.organizerId().equals(organizerId)) {
            throw ApiException.forbidden("Нет доступа к мероприятию");
        }
        EventVersionView version = eventApi.findVersion(eventId, event.currentVersion())
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        if (!VerificationKind.QR.name().equals(version.verificationType())) {
            throw new ApiException(ErrorCode.CONFLICT, "Мероприятие не является QR-мероприятием");
        }

        Instant now = clock.instant();
        for (QrToken token : qrTokenRepository.findByEventId(eventId)) {
            if (token.isActive()) {
                qrTokenRepository.save(token.revoked(now));
            }
        }

        String tokenValue = "qr_" + eventId + "_" + UUID.randomUUID().toString().replace("-", "");
        QrToken token = new QrToken(
                "qrt-" + sequence.incrementAndGet(),
                eventId,
                tokenValue,
                now,
                null
        );
        qrTokenRepository.save(token);
        return new QrTokenResult(
                token.id(),
                token.eventId(),
                token.token(),
                token.createdAt(),
                token.revokedAt()
        );
    }
}
