package ru.kazan.citythanks.shared.api;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.shared.domain.AuditLog;
import ru.kazan.citythanks.shared.infra.InMemoryAuditLogRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditServiceTest {

    private static final Instant NOW = Instant.parse("2026-05-01T10:00:00Z");

    @Test
    void appendsAuditLogsWithSequentialIdsAndUtcTimestamp() {
        AuditService auditService = new AuditService(
                new InMemoryAuditLogRepository(),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        auditService.log("organizer", "EVENT_CREATED", "Event", "evt-1", "version=1");
        auditService.log("system", "PIPELINE_STARTED", "Event", "evt-1", "version=1");

        List<AuditLog> auditLogs = auditService.findAll();
        assertThat(auditLogs).hasSize(2);
        assertThat(auditLogs.get(0).id()).isEqualTo("aud-1");
        assertThat(auditLogs.get(0).ts()).isEqualTo(NOW);
        assertThat(auditLogs.get(0).actor()).isEqualTo("organizer");
        assertThat(auditLogs.get(1).id()).isEqualTo("aud-2");
        assertThat(auditLogs.get(1).actor()).isEqualTo("system");
    }
}
