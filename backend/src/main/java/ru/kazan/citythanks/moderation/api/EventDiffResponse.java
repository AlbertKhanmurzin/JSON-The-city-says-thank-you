package ru.kazan.citythanks.moderation.api;

import java.util.List;

public record EventDiffResponse(
        String eventId,
        int fromVersion,
        int toVersion,
        List<FieldChange> changes
) {

    public EventDiffResponse {
        changes = changes == null ? List.of() : List.copyOf(changes);
    }

    public record FieldChange(String field, Object oldValue, Object newValue) {
    }
}
