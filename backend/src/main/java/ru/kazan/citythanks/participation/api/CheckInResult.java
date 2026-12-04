package ru.kazan.citythanks.participation.api;

public record CheckInResult(
        String participationId,
        String status,
        boolean walkIn,
        int pointsAccrued,
        int newBalance
) {
}
