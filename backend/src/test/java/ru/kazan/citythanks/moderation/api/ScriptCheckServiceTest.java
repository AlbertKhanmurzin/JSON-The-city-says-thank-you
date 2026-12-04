package ru.kazan.citythanks.moderation.api;

import org.junit.jupiter.api.Test;
import ru.kazan.citythanks.moderation.CheckFixtures;
import ru.kazan.citythanks.moderation.domain.CheckRegistry;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckVersion;
import ru.kazan.citythanks.moderation.domain.check.DatesNotInPastCheck;
import ru.kazan.citythanks.moderation.domain.check.EventsPerDayLimitCheck;
import ru.kazan.citythanks.moderation.domain.check.NoDuplicateCheck;
import ru.kazan.citythanks.moderation.domain.check.PointsWithinLimitCheck;
import ru.kazan.citythanks.moderation.domain.check.RequiredFieldsCheck;
import ru.kazan.citythanks.shared.api.AuditService;
import ru.kazan.citythanks.shared.domain.AuditLog;
import ru.kazan.citythanks.shared.infra.InMemoryAuditLogRepository;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScriptCheckServiceTest {

    @Test
    void runsAllChecksAndWritesEveryResultToAuditLog() {
        InMemoryAuditLogRepository auditLogRepository = new InMemoryAuditLogRepository();
        AuditService auditService = new AuditService(
                auditLogRepository,
                Clock.fixed(CheckFixtures.NOW, ZoneOffset.UTC)
        );
        CheckRegistry registry = new CheckRegistry(List.of(
                new RequiredFieldsCheck(),
                new DatesNotInPastCheck(),
                new NoDuplicateCheck(),
                new PointsWithinLimitCheck(),
                new EventsPerDayLimitCheck()
        ));
        ScriptCheckService service = new ScriptCheckService(registry, auditService);
        CheckVersion invalidVersion = CheckFixtures.withPoints(
                CheckFixtures.withTitle(CheckFixtures.survey(), " "), 101);

        ScriptCheckOutcome outcome = service.run(CheckFixtures.createContext(invalidVersion));

        assertThat(outcome.results())
                .extracting(CheckResult::code)
                .containsExactly(
                        "required_fields",
                        "dates_not_in_past",
                        "no_duplicate",
                        "points_within_limit",
                        "events_per_day_limit"
                );
        assertThat(outcome.failures())
                .extracting(CheckResult::code)
                .containsExactly("required_fields", "points_within_limit");
        assertThat(outcome.allPassed()).isFalse();

        List<AuditLog> auditLogs = auditService.findAll();
        assertThat(auditLogs).hasSize(5);
        assertThat(auditLogs)
                .extracting(AuditLog::action)
                .containsExactly(
                        "CHECK_FAILED",
                        "CHECK_PASSED",
                        "CHECK_PASSED",
                        "CHECK_FAILED",
                        "CHECK_PASSED"
                );
        assertThat(auditLogs).allSatisfy(auditLog -> {
            assertThat(auditLog.actor()).isEqualTo("script");
            assertThat(auditLog.entity()).isEqualTo("Event");
            assertThat(auditLog.entityId()).isEqualTo("evt-1");
            assertThat(auditLog.ts()).isEqualTo(CheckFixtures.NOW);
            assertThat(auditLog.details()).contains("version=1");
        });
        assertThat(auditLogs.get(0).details()).contains("required_fields");
        assertThat(auditLogs.get(3).details()).contains("points_within_limit");
    }

    @Test
    void reportsAllPassedForValidVersion() {
        AuditService auditService = new AuditService(
                new InMemoryAuditLogRepository(),
                Clock.fixed(CheckFixtures.NOW, ZoneOffset.UTC)
        );
        CheckRegistry registry = new CheckRegistry(List.of(
                new RequiredFieldsCheck(),
                new DatesNotInPastCheck(),
                new NoDuplicateCheck(),
                new PointsWithinLimitCheck(),
                new EventsPerDayLimitCheck()
        ));
        ScriptCheckService service = new ScriptCheckService(registry, auditService);

        ScriptCheckOutcome outcome = service.run(CheckFixtures.createContext(CheckFixtures.survey()));

        assertThat(outcome.allPassed()).isTrue();
        assertThat(outcome.failures()).isEmpty();
        assertThat(auditService.findAll()).hasSize(5);
    }
}
