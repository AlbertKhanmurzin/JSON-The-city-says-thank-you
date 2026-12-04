package ru.kazan.citythanks.participation.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.participation.domain.QrToken;
import ru.kazan.citythanks.participation.domain.port.QrTokenRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryQrTokenRepository implements QrTokenRepository {

    private final Map<String, QrToken> tokensById = new ConcurrentHashMap<>();
    private final Map<String, QrToken> tokensByValue = new ConcurrentHashMap<>();

    @Override
    public QrToken save(QrToken token) {
        tokensById.put(token.id(), token);
        tokensByValue.put(token.token(), token);
        return token;
    }

    @Override
    public Optional<QrToken> findByToken(String token) {
        return Optional.ofNullable(tokensByValue.get(token));
    }

    @Override
    public List<QrToken> findByEventId(String eventId) {
        return tokensById.values().stream()
                .filter(token -> token.eventId().equals(eventId))
                .toList();
    }
}
