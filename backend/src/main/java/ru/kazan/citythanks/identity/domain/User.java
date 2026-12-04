package ru.kazan.citythanks.identity.domain;

import java.util.List;
import java.util.Objects;

public record User(
        String id,
        String login,
        String displayName,
        Role role,
        UserLimits limits
) {

    public User {
        requireText(id, "id");
        requireText(login, "login");
        requireText(displayName, "displayName");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(limits, "limits");
    }

    public boolean hasPermission(Permission permission) {
        return role.hasPermission(permission);
    }

    public List<Permission> permissions() {
        return List.copyOf(role.permissions());
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " не должен быть пустым");
        }
    }
}
