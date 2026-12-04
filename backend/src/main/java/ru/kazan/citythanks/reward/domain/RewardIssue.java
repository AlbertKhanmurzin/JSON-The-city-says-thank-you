package ru.kazan.citythanks.reward.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Выданная награда: промокод или QR-сертификат.
 */
public record RewardIssue(
        String id,
        String userId,
        String rewardId,
        String title,
        RewardType type,
        int cost,
        String code,
        String qrPayload,
        String idempotencyKey,
        Instant createdAt
) {

    public RewardIssue {
        requireText(id, "id");
        requireText(userId, "userId");
        requireText(rewardId, "rewardId");
        requireText(title, "title");
        Objects.requireNonNull(type, "type");
        if (cost <= 0) {
            throw new IllegalArgumentException("cost должен быть положительным");
        }
        requireText(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(createdAt, "createdAt");
        if ((code == null || code.isBlank()) && (qrPayload == null || qrPayload.isBlank())) {
            throw new IllegalArgumentException("Нужен code или qrPayload");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }
}
