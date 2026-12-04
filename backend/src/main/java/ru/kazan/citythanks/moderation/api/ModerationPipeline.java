package ru.kazan.citythanks.moderation.api;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.moderation.domain.ModerationDecisionDraft;
import ru.kazan.citythanks.moderation.domain.agent.AgentAssessment;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponseValidator;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPromptBuilder;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Конвейер модерации: скрипты синхронно, агент асинхронно, решения append-only.
 */
@Service
public class ModerationPipeline implements ModerationApi {

    private static final String TIMEOUT_CODE = "timeout";
    private static final String UNAVAILABLE_CODE = "llm_unavailable";
    private static final String INVALID_OUTPUT_CODE = "invalid_llm_output";

    private final CheckContextFactory contextFactory;
    private final ScriptCheckService scriptCheckService;
    private final ModerationDecisionService decisionService;
    private final VerdictRegistry verdictRegistry;
    private final ModerationPromptBuilder promptBuilder;
    private final AgentResponseValidator responseValidator;
    private final ModerationAgent moderationAgent;
    private final ExecutorService pipelineExecutor;
    private final ScheduledExecutorService timeoutScheduler;
    private final Duration checkingTimeout;
    private final ConcurrentHashMap<String, PipelineRun> activeRuns = new ConcurrentHashMap<>();

    public ModerationPipeline(
            CheckContextFactory contextFactory,
            ScriptCheckService scriptCheckService,
            ModerationDecisionService decisionService,
            VerdictRegistry verdictRegistry,
            ModerationPromptBuilder promptBuilder,
            AgentResponseValidator responseValidator,
            ModerationAgent moderationAgent,
            @Qualifier("moderationPipelineExecutor") ExecutorService pipelineExecutor,
            @Qualifier("moderationTimeoutScheduler") ScheduledExecutorService timeoutScheduler,
            @Value("${moderation.checking-timeout:60s}") Duration checkingTimeout
    ) {
        if (checkingTimeout == null || checkingTimeout.isZero() || checkingTimeout.isNegative()) {
            throw new IllegalArgumentException("moderation.checking-timeout должен быть положительным");
        }
        this.contextFactory = contextFactory;
        this.scriptCheckService = scriptCheckService;
        this.decisionService = decisionService;
        this.verdictRegistry = verdictRegistry;
        this.promptBuilder = promptBuilder;
        this.responseValidator = responseValidator;
        this.moderationAgent = moderationAgent;
        this.pipelineExecutor = pipelineExecutor;
        this.timeoutScheduler = timeoutScheduler;
        this.checkingTimeout = checkingTimeout;
    }

    @Override
    public ModerationInfo startModeration(String eventId, int eventVersion) {
        Optional<ModerationDecision> existingDecision = decisionService.activeDecision(eventId, eventVersion);
        if (existingDecision.isPresent()) {
            return decisionService.info(eventId, eventVersion);
        }

        CheckContext context = contextFactory.build(eventId, eventVersion);
        PipelineRun run = new PipelineRun(eventId, eventVersion);
        if (activeRuns.putIfAbsent(run.key(), run) != null) {
            return decisionService.info(eventId, eventVersion);
        }

        ScriptCheckOutcome outcome;
        try {
            outcome = scriptCheckService.run(context);
        } catch (RuntimeException exception) {
            activeRuns.remove(run.key(), run);
            throw exception;
        }

        if (!outcome.allPassed()) {
            completeScriptRejection(run, context, outcome);
            return decisionService.info(eventId, eventVersion);
        }

        try {
            ModerationPrompt prompt = promptBuilder.build(context.version(), outcome.results());
            pipelineExecutor.execute(() -> runAgent(run, context, outcome, prompt));
            timeoutScheduler.schedule(
                    () -> completeAgentFallback(
                            run,
                            context,
                            outcome,
                            TIMEOUT_CODE,
                            "Превышено время проверки (" + checkingTimeout.toSeconds() + " c)"
                    ),
                    checkingTimeout.toMillis(),
                    TimeUnit.MILLISECONDS
            );
        } catch (RuntimeException exception) {
            completeAgentFallback(
                    run,
                    context,
                    outcome,
                    UNAVAILABLE_CODE,
                    "Не удалось запустить фоновую проверку: " + exception.getMessage()
            );
            return decisionService.info(eventId, eventVersion);
        }
        return ModerationInfo.checking();
    }

    @Override
    public ModerationInfo getInfo(String eventId, int eventVersion) {
        return decisionService.info(eventId, eventVersion);
    }

    private void runAgent(
            PipelineRun run,
            CheckContext context,
            ScriptCheckOutcome outcome,
            ModerationPrompt prompt
    ) {
        AgentResponse response;
        try {
            response = moderationAgent.assess(prompt);
        } catch (ModerationAgentException exception) {
            String code = exception.reason() == ModerationAgentException.Reason.TIMEOUT
                    ? TIMEOUT_CODE
                    : UNAVAILABLE_CODE;
            completeAgentFallback(run, context, outcome, code, exception.getMessage());
            return;
        } catch (RuntimeException exception) {
            completeAgentFallback(run, context, outcome, UNAVAILABLE_CODE, exception.getMessage());
            return;
        }

        AgentAssessment assessment;
        try {
            assessment = responseValidator.validate(response);
        } catch (RuntimeException exception) {
            completeAgentFallback(run, context, outcome, INVALID_OUTPUT_CODE, exception.getMessage());
            return;
        }
        completeAgentAssessment(run, context, outcome, assessment);
    }

    private void completeScriptRejection(
            PipelineRun run,
            CheckContext context,
            ScriptCheckOutcome outcome
    ) {
        if (!claim(run)) {
            return;
        }
        VerdictDefinition rejection = verdictRegistry.rejectionDefinition();
        String reason = outcome.failures().stream()
                .map(CheckResult::message)
                .distinct()
                .collect(Collectors.joining("; "));
        decisionService.append(new ModerationDecisionDraft(
                context.version().eventId(),
                context.version().version(),
                rejection.code(),
                DecisionSource.SCRIPT,
                null,
                null,
                List.of(),
                null,
                outcome.results(),
                reason,
                null,
                Map.of(),
                "script"
        ));
    }

    private void completeAgentAssessment(
            PipelineRun run,
            CheckContext context,
            ScriptCheckOutcome outcome,
            AgentAssessment assessment
    ) {
        if (!claim(run)) {
            return;
        }
        VerdictDefinition definition = verdictRegistry.require(assessment.verdict());
        String organizerComment = definition.showOrganizerComment()
                ? assessment.organizerComment()
                : null;
        String reason = null;
        if (!definition.publishes() && !definition.needsModeratorAttention()) {
            reason = organizerComment != null
                    ? organizerComment
                    : "Мероприятие отклонено автоматической проверкой";
        }
        decisionService.append(new ModerationDecisionDraft(
                context.version().eventId(),
                context.version().version(),
                assessment.verdict(),
                DecisionSource.AGENT,
                assessment.summary(),
                assessment.reasoning(),
                assessment.riskFlags(),
                organizerComment,
                outcome.results(),
                reason,
                null,
                Map.of(),
                "agent"
        ));
    }

    private void completeAgentFallback(
            PipelineRun run,
            CheckContext context,
            ScriptCheckOutcome outcome,
            String code,
            String message
    ) {
        if (!claim(run)) {
            return;
        }
        VerdictDefinition fallback = verdictRegistry.fallbackDefinition();
        String details = message == null || message.isBlank() ? code : message;
        String summary = switch (code) {
            case TIMEOUT_CODE -> "Превышено время автоматической проверки";
            case INVALID_OUTPUT_CODE -> "Агент вернул некорректный ответ";
            default -> "Агент автоматической проверки недоступен";
        };
        decisionService.append(new ModerationDecisionDraft(
                context.version().eventId(),
                context.version().version(),
                fallback.code(),
                DecisionSource.AGENT,
                summary,
                details,
                List.of(new RiskFlag(code, null, "Мероприятие не проверено агентом")),
                "Мероприятие отправлено модератору на ручную проверку.",
                outcome.results(),
                null,
                null,
                Map.of("fallback", code),
                "agent"
        ));
    }

    private boolean claim(PipelineRun run) {
        return activeRuns.remove(run.key(), run);
    }

    private record PipelineRun(String eventId, int eventVersion) {

        String key() {
            return eventId + ":" + eventVersion;
        }
    }
}
