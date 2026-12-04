package ru.kazan.citythanks.moderation.api;

public record ModerationFilter(
        String group,
        String verdict,
        String source,
        String verificationType,
        String organizerId,
        boolean changedOnly,
        boolean includeFinished
) {
}
