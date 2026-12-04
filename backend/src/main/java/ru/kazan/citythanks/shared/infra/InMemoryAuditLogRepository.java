package ru.kazan.citythanks.shared.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.shared.domain.AuditLog;
import ru.kazan.citythanks.shared.domain.port.AuditLogRepository;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class InMemoryAuditLogRepository implements AuditLogRepository {

    private final CopyOnWriteArrayList<AuditLog> auditLogs = new CopyOnWriteArrayList<>();

    @Override
    public AuditLog append(AuditLog auditLog) {
        auditLogs.add(auditLog);
        return auditLog;
    }

    @Override
    public List<AuditLog> findAll() {
        return List.copyOf(auditLogs);
    }
}
