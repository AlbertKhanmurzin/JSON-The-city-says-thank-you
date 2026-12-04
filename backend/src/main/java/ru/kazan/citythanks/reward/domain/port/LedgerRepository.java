package ru.kazan.citythanks.reward.domain.port;

import ru.kazan.citythanks.reward.domain.LedgerEntry;

import java.util.List;
import java.util.Optional;

public interface LedgerRepository {

    /**
     * Атомарно добавляет запись, если ключ идемпотентности ещё не использован.
     * Если запись с таким ключом уже есть, возвращается она без дублирования.
     */
    LedgerEntry appendIfAbsent(LedgerEntry entry);

    Optional<LedgerEntry> findByIdempotencyKey(String idempotencyKey);

    List<LedgerEntry> findByUserId(String userId);

    List<LedgerEntry> findByEventId(String eventId);

    int balance(String userId);
}
