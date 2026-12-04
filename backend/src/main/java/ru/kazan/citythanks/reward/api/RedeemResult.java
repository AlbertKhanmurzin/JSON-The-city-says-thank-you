package ru.kazan.citythanks.reward.api;

import java.time.Instant;

public record RedeemResult(
        String issueId,
        String rewardId,
        String title,
        String type,
        int cost,
        String code,
        String qrPayload,
        int newBalance,
        Instant createdAt
) {
}
