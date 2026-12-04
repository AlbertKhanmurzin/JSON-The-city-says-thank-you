package ru.kazan.citythanks.reward.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.reward.domain.LedgerEntry;
import ru.kazan.citythanks.reward.domain.LedgerEntryType;
import ru.kazan.citythanks.reward.domain.port.LedgerRepository;
import ru.kazan.citythanks.shared.api.AuditService;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class LedgerService {

    private final LedgerRepository ledgerRepository;
    private final AuditService auditService;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public LedgerService(LedgerRepository ledgerRepository, AuditService auditService, Clock clock) {
        this.ledgerRepository = ledgerRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    public int balance(String userId) {
        return ledgerRepository.balance(userId);
    }

    public List<LedgerEntryView> ledger(String userId) {
        List<LedgerEntry> entries = new ArrayList<>(ledgerRepository.findByUserId(userId));
        Collections.reverse(entries);
        return entries.stream().map(LedgerService::toView).toList();
    }

    public int accruedForEvent(String eventId, String userId) {
        return ledgerRepository.findByIdempotencyKey("accrual:" + eventId + ":" + userId)
                .map(LedgerEntry::amount)
                .orElse(0);
    }

    public AccrualResult accrueForEvent(String eventId, String userId, String participationId, int points) {
        if (points <= 0) {
            throw new IllegalArgumentException("points должен быть положительным");
        }
        String idempotencyKey = "accrual:" + eventId + ":" + userId;
        LedgerEntry entry = new LedgerEntry(
                "led-" + sequence.incrementAndGet(),
                userId,
                LedgerEntryType.ACCRUAL,
                points,
                eventId,
                null,
                participationId,
                idempotencyKey,
                clock.instant()
        );
        LedgerEntry stored = ledgerRepository.appendIfAbsent(entry);
        boolean created = stored.id().equals(entry.id());
        if (created) {
            auditService.log(
                    "system",
                    "LEDGER_ACCRUAL",
                    "Event",
                    eventId,
                    "userId=" + userId + "; amount=" + points
            );
        }
        return new AccrualResult(toView(stored), ledgerRepository.balance(userId), created);
    }

    public boolean hasEventAccruals(String eventId) {
        return ledgerRepository.findByEventId(eventId).stream()
                .anyMatch(entry -> entry.type() == LedgerEntryType.ACCRUAL);
    }

    public void revokeEventPoints(String eventId, List<String> userIds) {
        for (String userId : userIds.stream().distinct().toList()) {
            int amount = accruedForEvent(eventId, userId);
            if (amount <= 0) {
                continue;
            }
            LedgerEntry revocation = new LedgerEntry(
                    "led-v-" + sequence.incrementAndGet(),
                    userId,
                    LedgerEntryType.REVOCATION,
                    -amount,
                    eventId,
                    null,
                    null,
                    "revocation:" + eventId + ":" + userId,
                    clock.instant()
            );
            LedgerEntry stored = ledgerRepository.appendIfAbsent(revocation);
            if (stored.id().equals(revocation.id())) {
                auditService.log(
                        "system",
                        "LEDGER_REVOCATION",
                        "Event",
                        eventId,
                        "userId=" + userId + "; amount=" + (-amount)
                );
            }
        }
    }

    private static LedgerEntryView toView(LedgerEntry entry) {
        return new LedgerEntryView(
                entry.id(),
                entry.type().name(),
                entry.amount(),
                entry.eventId(),
                entry.rewardId(),
                entry.createdAt()
        );
    }
}
