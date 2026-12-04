package ru.kazan.citythanks.identity.api;

import java.util.List;

/**
 * Текущий аутентифицированный пользователь. Публичный DTO модуля identity для остальных модулей.
 */
public record CurrentUser(
        String id,
        String login,
        String displayName,
        String role,
        List<String> permissions,
        int maxPointsPerEvent,
        int maxEventsPerDay
) {

    public static final String REQUEST_ATTRIBUTE = CurrentUser.class.getName() + ".currentUser";

    public CurrentUser {
        permissions = List.copyOf(permissions);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
