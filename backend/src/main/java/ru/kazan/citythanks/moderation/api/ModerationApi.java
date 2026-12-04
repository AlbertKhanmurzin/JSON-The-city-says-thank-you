package ru.kazan.citythanks.moderation.api;

public interface ModerationApi {

    ModerationInfo startModeration(String eventId, int eventVersion);

    ModerationInfo getInfo(String eventId, int eventVersion);
}
