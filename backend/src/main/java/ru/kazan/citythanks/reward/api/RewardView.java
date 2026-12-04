package ru.kazan.citythanks.reward.api;

public record RewardView(
        String id,
        String title,
        String type,
        int cost,
        int stock,
        String description
) {
}
