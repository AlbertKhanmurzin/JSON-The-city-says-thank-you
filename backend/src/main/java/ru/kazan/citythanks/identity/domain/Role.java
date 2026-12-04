package ru.kazan.citythanks.identity.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum Role {

    RESIDENT(
            Permission.CATALOG_VIEW,
            Permission.EVENT_PARTICIPATE,
            Permission.REWARD_REDEEM
    ),
    ORGANIZER(
            Permission.CATALOG_VIEW,
            Permission.EVENT_CREATE,
            Permission.EVENT_EDIT_OWN,
            Permission.EVENT_VIEW_OWN,
            Permission.QR_GENERATE_OWN
    ),
    MODERATOR(
            Permission.CATALOG_VIEW,
            Permission.MODERATION_VIEW_ALL,
            Permission.MODERATION_DIFF_VIEW,
            Permission.MODERATION_DECIDE,
            Permission.AGENT_INSIGHTS_VIEW,
            Permission.AUDIT_VIEW
    );

    private final Set<Permission> permissions;

    Role(Permission... permissions) {
        this.permissions = Collections.unmodifiableSet(EnumSet.copyOf(Arrays.asList(permissions)));
    }

    public Set<Permission> permissions() {
        return permissions;
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
