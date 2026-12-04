package ru.kazan.citythanks.moderation.domain.verdict;

import java.util.Objects;

/**
 * Вердикт и его эффекты. Логика приложения опирается на эффекты, а не на код вердикта.
 */
public record VerdictDefinition(
        String code,
        String description,
        boolean publishes,
        boolean needsModeratorAttention,
        boolean showOrganizerComment,
        boolean assignableByModerator
) {

    public VerdictDefinition {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Код вердикта не должен быть пустым");
        }
        Objects.requireNonNull(description, "description");
    }

    public boolean requiresOrganizerComment() {
        return showOrganizerComment && needsModeratorAttention;
    }
}
