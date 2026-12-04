package ru.kazan.citythanks.identity.api;

/**
 * Имена разрешений для аннотаций и проверок без зависимости от domain-модуля.
 */
public final class Permissions {

    public static final String CATALOG_VIEW = "CATALOG_VIEW";
    public static final String EVENT_PARTICIPATE = "EVENT_PARTICIPATE";
    public static final String REWARD_REDEEM = "REWARD_REDEEM";

    public static final String EVENT_CREATE = "EVENT_CREATE";
    public static final String EVENT_EDIT_OWN = "EVENT_EDIT_OWN";
    public static final String EVENT_VIEW_OWN = "EVENT_VIEW_OWN";
    public static final String QR_GENERATE_OWN = "QR_GENERATE_OWN";

    public static final String MODERATION_VIEW_ALL = "MODERATION_VIEW_ALL";
    public static final String MODERATION_DIFF_VIEW = "MODERATION_DIFF_VIEW";
    public static final String MODERATION_DECIDE = "MODERATION_DECIDE";
    public static final String AGENT_INSIGHTS_VIEW = "AGENT_INSIGHTS_VIEW";
    public static final String AUDIT_VIEW = "AUDIT_VIEW";

    private Permissions() {
    }
}
