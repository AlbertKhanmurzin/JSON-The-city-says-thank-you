package ru.kazan.citythanks.reward.api;

import java.time.Instant;

public record LedgerEntryView(
        String id,
        String type,
        int amount,
        String eventId,
        String rewardId,
        Instant createdAt
) {
}
