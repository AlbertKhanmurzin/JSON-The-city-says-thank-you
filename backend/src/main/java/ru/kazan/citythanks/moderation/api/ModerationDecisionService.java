package ru.kazan.citythanks.moderation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.moderation.domain.CheckStatus;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.moderation.domain.ModerationDecisionDraft;
import ru.kazan.citythanks.moderation.domain.port.ModerationDecisionRepository;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;
import ru.kazan.citythanks.shared.api.AuditService;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ModerationDecisionService {

    private final ModerationDecisionRepository decisionRepository;
    private final VerdictRegistry verdictRegistry;
    private final AuditService auditService;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public ModerationDecisionService(
            ModerationDecisionRepository decisionRepository,
            VerdictRegistry verdictRegistry,
            AuditService auditService,
            Clock clock
    ) {
        this.decisionRepository = decisionRepository;
        this.verdictRegistry = verdictRegistry;
        this.auditService = auditService;
        this.clock = clock;
    }

    public ModerationDecision append(ModerationDecisionDraft draft) {
        ModerationDecision decision = new ModerationDecision(
                "dec-" + sequence.incrementAndGet(),
                draft.eventId(),
                draft.eventVersion(),
                draft.verdict(),
                draft.source(),
                draft.summary(),
                draft.reasoning(),
                draft.riskFlags(),
                draft.organizerComment(),
                draft.checkResults(),
                draft.reason(),
                draft.pointsPolicy(),
                draft.llmMeta(),
                draft.authorId(),
                clock.instant()
        );
        decisionRepository.append(decision);
        auditService.log(
                draft.authorId() == null || draft.authorId().isBlank() ? "system" : draft.authorId(),
                "MODERATION_DECISION",
                "Event",
                draft.eventId(),
                "verdict=" + draft.verdict() + "; source=" + draft.source()
                        + "; version=" + draft.eventVersion()
        );
        return decision;
    }

    public Optional<ModerationDecision> activeDecision(String eventId, int eventVersion) {
        return decisionRepository.findActive(eventId, eventVersion);
    }

    public List<ModerationDecision> history(String eventId) {
        return decisionRepository.findByEventId(eventId);
    }

    public List<ModerationDecision> decisionsForVersion(String eventId, int eventVersion) {
        return decisionRepository.findByEventIdAndVersion(eventId, eventVersion);
    }

    public ModerationInfo info(String eventId, int eventVersion) {
        Optional<ModerationDecision> active = activeDecision(eventId, eventVersion);
        if (active.isEmpty()) {
            return ModerationInfo.checking();
        }

        ModerationDecision decision = active.get();
        VerdictDefinition definition = verdictRegistry.require(decision.verdict());
        ModerationStatus status = resolveStatus(decision.source(), definition);
        List<CheckResultInfo> failures = decision.checkResults().stream()
                .filter(result -> result.status() == CheckStatus.FAIL)
                .map(result -> new CheckResultInfo(
                        result.code(),
                        result.status().name(),
                        result.message()
                ))
                .toList();

        return new ModerationInfo(
                status,
                decision.verdict(),
                decision.source().name(),
                definition.showOrganizerComment() ? decision.organizerComment() : null,
                status == ModerationStatus.DENIED ? decision.reason() : null,
                failures,
                agentNoIssues(eventId, eventVersion),
                isPriority(decision, definition, eventVersion)
        );
    }

    private ModerationStatus resolveStatus(DecisionSource source, VerdictDefinition definition) {
        if (definition.publishes()) {
            return source == DecisionSource.MODERATOR
                    ? ModerationStatus.PUBLISHED
                    : ModerationStatus.PENDING_MODERATION;
        }
        if (definition.needsModeratorAttention()) {
            return ModerationStatus.NEEDS_REVISION;
        }
        return ModerationStatus.DENIED;
    }

    private boolean agentNoIssues(String eventId, int eventVersion) {
        return decisionsForVersion(eventId, eventVersion).stream()
                .filter(decision -> decision.source() == DecisionSource.AGENT)
                .reduce((first, second) -> second)
                .map(decision -> verdictRegistry.require(decision.verdict()).publishes()
                        && decision.riskFlags().isEmpty())
                .orElse(false);
    }

    private boolean isPriority(
            ModerationDecision decision,
            VerdictDefinition definition,
            int eventVersion
    ) {
        if (decision.source() != DecisionSource.AGENT) {
            return false;
        }
        if (definition.needsModeratorAttention()) {
            return true;
        }
        if (definition.publishes()) {
            return previousVersionWasDeniedByModerator(decision.eventId(), eventVersion);
        }
        return false;
    }

    private boolean previousVersionWasDeniedByModerator(String eventId, int eventVersion) {
        if (eventVersion <= 1) {
            return false;
        }
        List<ModerationDecision> previousVersionDecisions = decisionsForVersion(eventId, eventVersion - 1);
        if (previousVersionDecisions.isEmpty()) {
            return false;
        }
        ModerationDecision last = previousVersionDecisions.get(previousVersionDecisions.size() - 1);
        if (last.source() != DecisionSource.MODERATOR) {
            return false;
        }
        VerdictDefinition definition = verdictRegistry.require(last.verdict());
        return resolveStatus(last.source(), definition) == ModerationStatus.DENIED;
    }
}
