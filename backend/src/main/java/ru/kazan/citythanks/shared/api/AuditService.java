package ru.kazan.citythanks.shared.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.shared.domain.AuditLog;
import ru.kazan.citythanks.shared.domain.port.AuditLogRepository;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Фасад записи в журнал аудита для всех модулей.
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    public AuditLog log(String actor, String action, String entity, String entityId, String details) {
        AuditLog entry = new AuditLog(
                "aud-" + sequence.incrementAndGet(),
                clock.instant(),
                Objects.requireNonNull(actor, "actor"),
                Objects.requireNonNull(action, "action"),
                Objects.requireNonNull(entity, "entity"),
                entityId,
                details
        );
        return auditLogRepository.append(entry);
    }

    public List<AuditLog> findAll() {
        return auditLogRepository.findAll();
    }
}
