package ru.kazan.citythanks.event.web;

import ru.kazan.citythanks.event.domain.Event;
import ru.kazan.citythanks.event.domain.EventVersion;
import ru.kazan.citythanks.moderation.api.CheckResultInfo;
import ru.kazan.citythanks.moderation.api.ModerationInfo;

import java.util.List;
import java.util.Map;

final class OrganizerEventMapper {

    private OrganizerEventMapper() {
    }

    static OrganizerEventResponse toResponse(
            Event event,
            EventVersion version,
            ModerationInfo moderation
    ) {
        return toResponse(event, version, moderation, List.of(), List.of());
    }

    static OrganizerEventResponse toResponse(
            Event event,
            EventVersion version,
            ModerationInfo moderation,
            List<String> warnings,
            List<String> lockedFields
    ) {
        return new OrganizerEventResponse(
                event.id(),
                event.currentVersion(),
                moderation.status().name(),
                moderation.verdict(),
                moderation.decisionSource(),
                moderation.organizerComment(),
                moderation.denyReason(),
                toCheckFailures(moderation.checkFailures()),
                warnings,
                lockedFields,
                toVersionData(version)
        );
    }

    static OrganizerEventDetailResponse toDetail(
            Event event,
            List<EventVersion> versions,
            Map<Integer, ModerationInfo> moderationByVersion,
            List<String> lockedFields,
            List<OrganizerEventDetailResponse.Participant> participants,
            List<OrganizerEventDetailResponse.Registration> registrations
    ) {
        EventVersion currentVersion = versions.stream()
                .filter(version -> version.version() == event.currentVersion())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Текущая версия мероприятия не найдена"));
        ModerationInfo currentModeration = moderationByVersion.getOrDefault(
                event.currentVersion(), ModerationInfo.checking());

        return new OrganizerEventDetailResponse(
                event.id(),
                event.currentVersion(),
                currentModeration.status().name(),
                currentModeration.verdict(),
                currentModeration.decisionSource(),
                currentModeration.organizerComment(),
                currentModeration.denyReason(),
                toCheckFailures(currentModeration.checkFailures()),
                List.of(),
                lockedFields,
                toVersionData(currentVersion),
                versions.stream()
                        .map(version -> toHistoryItem(
                                version,
                                moderationByVersion.getOrDefault(version.version(), ModerationInfo.checking())))
                        .toList(),
                participants,
                registrations
        );
    }

    private static List<OrganizerEventResponse.CheckFailure> toCheckFailures(List<CheckResultInfo> failures) {
        return failures.stream()
                .map(failure -> new OrganizerEventResponse.CheckFailure(
                        failure.code(), failure.status(), failure.message()))
                .toList();
    }

    private static OrganizerEventResponse.VersionData toVersionData(EventVersion version) {
        return new OrganizerEventResponse.VersionData(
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
                        .map(question -> new OrganizerEventResponse.SurveyQuestionData(
                                question.id(),
                                question.text(),
                                question.type(),
                                question.required(),
                                question.options().stream()
                                        .map(option -> new OrganizerEventResponse.SurveyOptionData(
                                                option.id(), option.text()))
                                        .toList()
                        ))
                        .toList()
        );
    }

    private static OrganizerEventDetailResponse.VersionHistoryItem toHistoryItem(
            EventVersion version,
            ModerationInfo moderation
    ) {
        return new OrganizerEventDetailResponse.VersionHistoryItem(
                version.version(),
                version.createdAt(),
                version.createdBy(),
                version.title(),
                version.points(),
                version.verificationType(),
                moderation.status().name()
        );
    }
}
