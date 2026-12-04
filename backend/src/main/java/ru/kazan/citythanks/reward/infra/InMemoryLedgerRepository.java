package ru.kazan.citythanks.reward.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.reward.domain.LedgerEntry;
import ru.kazan.citythanks.reward.domain.port.LedgerRepository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class InMemoryLedgerRepository implements LedgerRepository {

    private final List<LedgerEntry> entries = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, LedgerEntry> entriesByIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public synchronized LedgerEntry appendIfAbsent(LedgerEntry entry) {
        LedgerEntry existing = entriesByIdempotencyKey.putIfAbsent(entry.idempotencyKey(), entry);
        if (existing != null) {
            return existing;
        }
        entries.add(entry);
        return entry;
    }

    @Override
    public Optional<LedgerEntry> findByIdempotencyKey(String idempotencyKey) {
        return Optional.ofNullable(entriesByIdempotencyKey.get(idempotencyKey));
    }

    @Override
    public List<LedgerEntry> findByUserId(String userId) {
        return entries.stream()
                .filter(entry -> entry.userId().equals(userId))
                .toList();
    }

    @Override
    public List<LedgerEntry> findByEventId(String eventId) {
        return entries.stream()
                .filter(entry -> eventId.equals(entry.eventId()))
                .toList();
    }

    @Override
    public int balance(String userId) {
        return findByUserId(userId).stream()
                .mapToInt(LedgerEntry::amount)
                .sum();
    }
}
