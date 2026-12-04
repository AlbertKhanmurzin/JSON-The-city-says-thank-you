package ru.kazan.citythanks.participation.domain.port;

import ru.kazan.citythanks.participation.domain.QrToken;

import java.util.List;
import java.util.Optional;

public interface QrTokenRepository {

    QrToken save(QrToken token);

    Optional<QrToken> findByToken(String token);

    List<QrToken> findByEventId(String eventId);
}
