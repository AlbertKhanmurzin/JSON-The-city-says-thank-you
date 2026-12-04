package ru.kazan.citythanks.reward.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Неизменяемая запись журнала баллов. Баланс пользователя — сумма amount всех его записей.
 */
public record LedgerEntry(
        String id,
        String userId,
        LedgerEntryType type,
        int amount,
        String eventId,
        String rewardId,
        String participationId,
        String idempotencyKey,
        Instant createdAt
) {

    public LedgerEntry {
        requireText(id, "id");
        requireText(userId, "userId");
        Objects.requireNonNull(type, "type");
        requireText(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(createdAt, "createdAt");
        if (amount == 0) {
            throw new IllegalArgumentException("amount не должен быть нулевым");
        }
        if (type == LedgerEntryType.ACCRUAL && amount < 0) {
            throw new IllegalArgumentException("Начисление должно быть положительным");
        }
        if (type == LedgerEntryType.REDEMPTION && amount > 0) {
            throw new IllegalArgumentException("Списание должно быть отрицательным");
        }
        if (type == LedgerEntryType.REVOCATION && amount > 0) {
            throw new IllegalArgumentException("Изъятие баллов должно быть отрицательным");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
