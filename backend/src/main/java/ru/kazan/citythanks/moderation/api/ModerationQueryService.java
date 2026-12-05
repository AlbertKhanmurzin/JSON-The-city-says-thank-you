package ru.kazan.citythanks.moderation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.shared.api.AuditService;
import ru.kazan.citythanks.shared.domain.AuditLog;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;
import ru.kazan.citythanks.shared.web.PageResponse;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class ModerationQueryService {

    private static final String GROUP_PRIORITY = "PRIORITY";
    private static final String GROUP_SUPERVISION = "SUPERVISION";
    private static final String GROUP_ALL = "ALL";

    private final EventApi eventApi;
    private final ModerationDecisionService decisionService;
    private final ParticipationApi participationApi;
    private final AuditService auditService;
    private final Clock clock;

    public ModerationQueryService(
            EventApi eventApi,
            ModerationDecisionService decisionService,
            ParticipationApi participationApi,
            AuditService auditService,
            Clock clock
    ) {
        this.eventApi = eventApi;
        this.decisionService = decisionService;
        this.participationApi = participationApi;
        this.auditService = auditService;
        this.clock = clock;
    }

    public List<ModerationEventDetailResponse> list(ModerationFilter filter) {
        String groupFilter = normalizeGroup(filter.group());
        String verdictFilter = trimToNull(filter.verdict());
        String sourceFilter = trimToNull(filter.source());
        String verificationTypeFilter = trimToNull(filter.verificationType());
        String organizerFilter = trimToNull(filter.organizerId());
        Instant now = clock.instant();

        return eventApi.findAll().stream()
                .map(this::snapshot)
                .flatMap(Optional::stream)
                .filter(snapshot -> matchesGroup(snapshot, groupFilter))
                .filter(snapshot -> verdictFilter == null
                        || snapshot.activeDecision().verdict().equalsIgnoreCase(verdictFilter))
                .filter(snapshot -> sourceFilter == null
                        || snapshot.activeDecision().source().name().equalsIgnoreCase(sourceFilter))
                .filter(snapshot -> verificationTypeFilter == null
                        || snapshot.version().verificationType().equalsIgnoreCase(verificationTypeFilter))
                .filter(snapshot -> organizerFilter == null
                        || snapshot.event().organizerId().equals(organizerFilter))
                .filter(snapshot -> !filter.changedOnly() || isChanged(snapshot.event()))
                .filter(snapshot -> filter.includeFinished() || !isFinished(snapshot.version(), now))
                .sorted(Comparator
                        .comparing((EventSnapshot snapshot) -> snapshot.version().startsAt())
                        .thenComparing(snapshot -> snapshot.event().id()))
                .map(snapshot -> toDetailResponse(snapshot, now))
                .toList();
    }

    public ModerationEventDetailResponse detail(String eventId) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        if (event.moderatorSeenVersion() < event.currentVersion()) {
            event = eventApi.markModeratorSeen(eventId, event.currentVersion());
        }
        EventVersionView currentVersion = eventApi.findVersion(eventId, event.currentVersion())
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        ModerationDecision activeDecision = decisionService
                .activeDecision(eventId, event.currentVersion())
                .orElse(null);
        ModerationInfo info = decisionService.info(eventId, event.currentVersion());
        return toDetailResponse(
                new EventSnapshot(event, currentVersion, info, activeDecision),
                clock.instant()
        );
    }

    public EventDiffResponse diff(String eventId, Integer fromVersion, Integer toVersion) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        int to = toVersion == null ? event.currentVersion() : toVersion;
        int from = fromVersion == null ? to - 1 : fromVersion;
        EventVersionView oldVersion = eventApi.findVersion(eventId, from)
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        EventVersionView newVersion = eventApi.findVersion(eventId, to)
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));

        List<EventDiffResponse.FieldChange> changes = new ArrayList<>();
        addChange(changes, "title", oldVersion.title(), newVersion.title());
        addChange(changes, "description", oldVersion.description(), newVersion.description());
        addChange(changes, "imageUrl", oldVersion.imageUrl(), newVersion.imageUrl());
        addChange(changes, "points", oldVersion.points(), newVersion.points());
        addChange(changes, "startsAt", oldVersion.startsAt(), newVersion.startsAt());
        addChange(changes, "endsAt", oldVersion.endsAt(), newVersion.endsAt());
        addChange(changes, "verificationType", oldVersion.verificationType(), newVersion.verificationType());
        addChange(changes, "surveyQuestions", oldVersion.surveyQuestions(), newVersion.surveyQuestions());
        addChange(changes, "slots", oldVersion.slots(), newVersion.slots());
        addChange(changes, "secretWord", oldVersion.secretWord(), newVersion.secretWord());
        return new EventDiffResponse(eventId, from, to, changes);
    }

    public PageResponse<AuditLogItemResponse> auditLogs(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<AuditLog> auditLogs = new ArrayList<>(auditService.findAll());
        Collections.reverse(auditLogs);

        int fromIndex = Math.min(safePage * safeSize, auditLogs.size());
        int toIndex = Math.min(fromIndex + safeSize, auditLogs.size());
        List<AuditLogItemResponse> items = auditLogs.subList(fromIndex, toIndex).stream()
                .map(auditLog -> new AuditLogItemResponse(
                        auditLog.id(),
                        auditLog.ts(),
                        auditLog.actor(),
                        auditLog.action(),
                        auditLog.entity(),
                        auditLog.entityId(),
                        auditLog.details()
                ))
                .toList();
        return PageResponse.of(items, safePage, safeSize, auditLogs.size());
    }

    private Optional<EventSnapshot> snapshot(EventView event) {
        Optional<EventVersionView> currentVersion = eventApi.findVersion(event.id(), event.currentVersion());
        if (currentVersion.isEmpty()) {
            return Optional.empty();
        }
        ModerationDecision activeDecision = decisionService
                .activeDecision(event.id(), event.currentVersion())
                .orElse(null);
        ModerationInfo info = decisionService.info(event.id(), event.currentVersion());
        return Optional.of(new EventSnapshot(event, currentVersion.get(), info, activeDecision));
    }

    private ModerationEventDetailResponse toDetailResponse(EventSnapshot snapshot, Instant now) {
        EventView event = snapshot.event();
        List<EventVersionView> versions = eventApi.findVersions(event.id());
        List<ModerationDecision> decisions = decisionService.history(event.id());

        return new ModerationEventDetailResponse(
                event.id(),
                event.organizerId(),
                event.currentVersion(),
                event.moderatorSeenVersion(),
                event.moderatorSeenVersion() == 0,
                isChanged(event),
                group(snapshot),
                bucket(snapshot, now),
                snapshot.info().agentNoIssues(),
                toVersionData(snapshot.version()),
                snapshot.activeDecision() == null ? null : toDecisionData(snapshot.activeDecision()),
                versions.stream()
                        .map(version -> new ModerationEventDetailResponse.VersionHistoryItem(
                                version.version(),
                                version.createdAt(),
                                version.createdBy(),
                                version.title(),
                                version.points(),
                                version.verificationType(),
                                decisionService.info(event.id(), version.version()).status().name()
                        ))
                        .toList(),
                decisions.stream().map(this::toDecisionData).toList(),
                participationApi.countRegistrations(event.id()),
                participationApi.countParticipations(event.id())
        );
    }

    private ModerationDecisionData toDecisionData(ModerationDecision decision) {
        return new ModerationDecisionData(
                decision.id(),
                decision.eventVersion(),
                decision.verdict(),
                decision.source().name(),
                decision.summary(),
                decision.reasoning(),
                decision.riskFlags().stream()
                        .map(flag -> new ModerationDecisionData.RiskFlagData(
                                flag.code(), flag.field(), flag.comment()))
                        .toList(),
                decision.organizerComment(),
                decision.checkResults().stream()
                        .map(result -> new ModerationDecisionData.CheckResultData(
                                result.code(), result.status().name(), result.message()))
                        .toList(),
                decision.reason(),
                decision.pointsPolicy() == null ? null : decision.pointsPolicy().name(),
                decision.createdAt()
        );
    }

    private static ModerationVersionData toVersionData(EventVersionView version) {
        return new ModerationVersionData(
                version.version(),
                version.title(),
                version.description(),
                version.imageUrl(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                version.verificationType(),
                version.secretWord(),
                version.slots(),
                version.surveyQuestions() == null ? null : version.surveyQuestions().stream()
                        .map(question -> new ModerationVersionData.SurveyQuestionData(
                                question.id(),
                                question.text(),
                                question.type(),
                                question.required(),
                                question.options().stream()
                                        .map(option -> new ModerationVersionData.SurveyOptionData(
                                                option.id(), option.text()))
                                        .toList()
                        ))
                        .toList()
        );
    }

    private static void addChange(
            List<EventDiffResponse.FieldChange> changes,
            String field,
            Object oldValue,
            Object newValue
    ) {
        if (!Objects.equals(oldValue, newValue)) {
            changes.add(new EventDiffResponse.FieldChange(field, oldValue, newValue));
        }
    }

    private static boolean matchesGroup(EventSnapshot snapshot, String groupFilter) {
        if (GROUP_ALL.equals(groupFilter)) {
            return true;
        }
        return group(snapshot).equals(groupFilter);
    }

    private static String group(EventSnapshot snapshot) {
        return snapshot.info().priority() ? GROUP_PRIORITY : GROUP_SUPERVISION;
    }

    private static ModerationBucket bucket(EventSnapshot snapshot, Instant now) {
        if (isFinished(snapshot.version(), now)) {
            return ModerationBucket.FINISHED;
        }
        if (snapshot.activeDecision() == null) {
            return ModerationBucket.NEW;
        }
        if (snapshot.activeDecision().source() == DecisionSource.AGENT
                && (snapshot.info().status() == ModerationStatus.PENDING_MODERATION
                || snapshot.info().status() == ModerationStatus.NEEDS_REVISION)) {
            return ModerationBucket.NEW;
        }
        return ModerationBucket.PROCESSED;
    }

    private static boolean isChanged(EventView event) {
        return event.moderatorSeenVersion() > 0
                && event.currentVersion() > event.moderatorSeenVersion();
    }

    private static boolean isFinished(EventVersionView version, Instant now) {
        return version.endsAt().isBefore(now);
    }

    private static String normalizeGroup(String group) {
        String normalized = group == null || group.isBlank()
                ? GROUP_ALL
                : group.trim().toUpperCase(Locale.ROOT);
        if (!GROUP_ALL.equals(normalized)
                && !GROUP_PRIORITY.equals(normalized)
                && !GROUP_SUPERVISION.equals(normalized)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Неизвестная группа: " + group);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record EventSnapshot(
            EventView event,
            EventVersionView version,
            ModerationInfo info,
            ModerationDecision activeDecision
    ) {
    }
}
