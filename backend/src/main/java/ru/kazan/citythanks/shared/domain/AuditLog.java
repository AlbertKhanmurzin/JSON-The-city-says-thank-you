package ru.kazan.citythanks.shared.domain;

import java.time.Instant;

/**
 * Запись журнала аудита. Журнал append-only: записи не изменяются и не удаляются.
 */
public record AuditLog(
        String id,
        Instant ts,
        String actor,
        String action,
        String entity,
        String entityId,
        String details
) {
}
