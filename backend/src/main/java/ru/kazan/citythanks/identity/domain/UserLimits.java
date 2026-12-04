package ru.kazan.citythanks.identity.domain;

/**
 * Лимиты пользователя из docs/SPEC.md: не более 100 баллов за мероприятие и 10 новых мероприятий в сутки.
 */
public record UserLimits(int maxPointsPerEvent, int maxEventsPerDay) {

    public static final int DEFAULT_MAX_POINTS_PER_EVENT = 100;
    public static final int DEFAULT_MAX_EVENTS_PER_DAY = 10;

    private static final UserLimits DEFAULTS =
            new UserLimits(DEFAULT_MAX_POINTS_PER_EVENT, DEFAULT_MAX_EVENTS_PER_DAY);

    public UserLimits {
        if (maxPointsPerEvent <= 0) {
            throw new IllegalArgumentException("maxPointsPerEvent должен быть положительным");
        }
        if (maxEventsPerDay <= 0) {
            throw new IllegalArgumentException("maxEventsPerDay должен быть положительным");
        }
    }

    public static UserLimits defaults() {
        return DEFAULTS;
    }
}
