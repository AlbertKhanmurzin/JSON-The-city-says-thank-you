package ru.kazan.citythanks.participation.api;

public record ParticipationResult(
        String participationId,
        String status,
        int pointsAccrued,
        int newBalance
) {
}
