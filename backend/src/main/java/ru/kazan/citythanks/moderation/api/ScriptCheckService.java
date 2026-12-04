package ru.kazan.citythanks.moderation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckRegistry;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.shared.api.AuditService;

import java.util.List;

@Service
public class ScriptCheckService {

    private final CheckRegistry checkRegistry;
    private final AuditService auditService;

    public ScriptCheckService(CheckRegistry checkRegistry, AuditService auditService) {
        this.checkRegistry = checkRegistry;
        this.auditService = auditService;
    }

    public ScriptCheckOutcome run(CheckContext context) {
        List<CheckResult> results = checkRegistry.run(context);
        for (CheckResult result : results) {
            auditService.log(
                    "script",
                    result.status() == CheckStatus.PASS ? "CHECK_PASSED" : "CHECK_FAILED",
                    "Event",
                    context.version().eventId(),
                    "version=" + context.version().version()
                            + "; code=" + result.code()
                            + "; message=" + result.message()
            );
        }
        return ScriptCheckOutcome.from(results);
    }
}
