package ru.kazan.citythanks.shared.domain.port;

import ru.kazan.citythanks.shared.domain.AuditLog;

import java.util.List;

public interface AuditLogRepository {

    AuditLog append(AuditLog auditLog);

    List<AuditLog> findAll();
}
