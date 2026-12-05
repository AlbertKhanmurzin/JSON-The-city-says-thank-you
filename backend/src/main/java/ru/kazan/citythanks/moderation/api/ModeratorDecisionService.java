package ru.kazan.citythanks.moderation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.moderation.domain.ModerationDecisionDraft;
import ru.kazan.citythanks.moderation.domain.PointsPolicy;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;
import ru.kazan.citythanks.participation.api.ParticipantInfo;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.reward.api.RewardApi;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.util.List;
import java.util.Map;

@Service
public class ModeratorDecisionService {

    private final EventApi eventApi;
    private final ModerationDecisionService decisionService;
    private final VerdictRegistry verdictRegistry;
    private final ParticipationApi participationApi;
    private final RewardApi rewardApi;

    public ModeratorDecisionService(
            EventApi eventApi,
            ModerationDecisionService decisionService,
            VerdictRegistry verdictRegistry,
            ParticipationApi participationApi,
            RewardApi rewardApi
    ) {
        this.eventApi = eventApi;
        this.decisionService = decisionService;
        this.verdictRegistry = verdictRegistry;
        this.participationApi = participationApi;
        this.rewardApi = rewardApi;
    }

    public synchronized ModerationDecision decide(
            String eventId,
            String moderatorId,
            ModeratorDecisionCommand command
    ) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        if (command.expectedVersion() == null || command.expectedVersion() != event.currentVersion()) {
            throw new ApiException(
                    ErrorCode.VERSION_MISMATCH,
                    "Мероприятие изменено, обновите карточку"
            );
        }

        String verdictCode = trimToNull(command.verdict());
        if (verdictCode == null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Укажите вердикт");
        }
        VerdictDefinition definition = verdictRegistry.find(verdictCode)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.VALIDATION_ERROR,
                        "Неизвестный вердикт: " + verdictCode
                ));
        if (!definition.assignableByModerator()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Этот вердикт недоступен модератору"
            );
        }

        String reason = trimToNull(command.reason());
        String organizerComment = trimToNull(command.organizerComment());
        if (!definition.publishes() && !definition.needsModeratorAttention() && reason == null) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Для запрета мероприятия укажите reason"
            );
        }
        if (definition.needsModeratorAttention() && organizerComment == null) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Для возврата организатору укажите organizerComment"
            );
        }

        PointsPolicy pointsPolicy = null;
        boolean deniesEvent = !definition.publishes() && !definition.needsModeratorAttention();
        ModerationStatus currentStatus = decisionService.info(eventId, event.currentVersion()).status();
        if (deniesEvent
                && currentStatus == ModerationStatus.PUBLISHED
                && rewardApi.hasEventAccruals(eventId)) {
            if (command.pointsPolicy() == null) {
                throw new ApiException(
                        ErrorCode.VALIDATION_ERROR,
                        "Для отзыва мероприятия с начисленными баллами укажите pointsPolicy"
                );
            }
            pointsPolicy = command.pointsPolicy();
        }

        ModerationDecision decision = decisionService.append(new ModerationDecisionDraft(
                eventId,
                event.currentVersion(),
                definition.code(),
                DecisionSource.MODERATOR,
                null,
                null,
                List.of(),
                organizerComment,
                List.of(),
                reason,
                pointsPolicy,
                Map.of(),
                moderatorId
        ));
        eventApi.markModeratorSeen(eventId, event.currentVersion());
        if (pointsPolicy == PointsPolicy.REVOKE) {
            List<String> userIds = participationApi.participantsByEvent(eventId).stream()
                    .map(ParticipantInfo::userId)
                    .distinct()
                    .toList();
            rewardApi.revokeEventPoints(eventId, userIds);
        }
        return decision;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
