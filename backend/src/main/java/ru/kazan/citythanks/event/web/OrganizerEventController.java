package ru.kazan.citythanks.event.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.event.api.EventService;
import ru.kazan.citythanks.event.domain.EventVersion;
import ru.kazan.citythanks.event.domain.EventVersionDraft;
import ru.kazan.citythanks.event.domain.SurveyOption;
import ru.kazan.citythanks.event.domain.SurveyQuestion;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.IdentityApi;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationInfo;
import ru.kazan.citythanks.participation.api.ParticipantInfo;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.participation.api.RegistrationInfo;
import ru.kazan.citythanks.reward.api.RewardApi;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/organizer/events")
public class OrganizerEventController {

    private final EventService eventService;
    private final ModerationApi moderationApi;
    private final ParticipationApi participationApi;
    private final IdentityApi identityApi;
    private final RewardApi rewardApi;
    private final CurrentUserProvider currentUserProvider;

    public OrganizerEventController(
            EventService eventService,
            ModerationApi moderationApi,
            ParticipationApi participationApi,
            IdentityApi identityApi,
            RewardApi rewardApi,
            CurrentUserProvider currentUserProvider
    ) {
        this.eventService = eventService;
        this.moderationApi = moderationApi;
        this.participationApi = participationApi;
        this.identityApi = identityApi;
        this.rewardApi = rewardApi;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @RequirePermission(Permissions.EVENT_CREATE)
    public OrganizerEventResponse create(@RequestBody EventUpsertRequest request) {
        CurrentUser organizer = currentUserProvider.currentUser();
        EventService.OwnedEvent created = eventService.createEvent(toDraft(request), organizer.id());
        ModerationInfo moderation = moderationApi.startModeration(
                created.event().id(),
                created.event().currentVersion()
        );
        return OrganizerEventMapper.toResponse(created.event(), created.currentVersion(), moderation);
    }

    @GetMapping
    @RequirePermission(Permissions.EVENT_VIEW_OWN)
    public List<OrganizerEventResponse> list() {
        CurrentUser organizer = currentUserProvider.currentUser();
        return eventService.findByOrganizer(organizer.id()).stream()
                .map(event -> {
                    EventVersion currentVersion = eventService.requireVersion(
                            event.id(), event.currentVersion());
                    ModerationInfo moderation = moderationApi.getInfo(
                            event.id(), event.currentVersion());
                    return OrganizerEventMapper.toResponse(
                            event,
                            currentVersion,
                            moderation,
                            List.of(),
                            eventService.lockedFields(event.id())
                    );
                })
                .toList();
    }

    @PutMapping("/{id}")
    @RequirePermission(Permissions.EVENT_EDIT_OWN)
    public OrganizerEventResponse update(
            @PathVariable String id,
            @RequestBody EventUpsertRequest request
    ) {
        CurrentUser organizer = currentUserProvider.currentUser();
        EventService.EditResult result = eventService.editEvent(id, organizer.id(), toDraft(request));
        return OrganizerEventMapper.toResponse(
                result.event(),
                result.version(),
                result.moderation(),
                result.warnings(),
                result.lockedFields()
        );
    }

    @GetMapping("/{id}")
    @RequirePermission(Permissions.EVENT_VIEW_OWN)
    public OrganizerEventDetailResponse get(@PathVariable String id) {
        CurrentUser organizer = currentUserProvider.currentUser();
        EventService.OwnedEvent ownedEvent = eventService.getOwnedEvent(id, organizer.id());
        Map<Integer, ModerationInfo> moderationByVersion = new HashMap<>();
        for (EventVersion version : ownedEvent.versions()) {
            moderationByVersion.put(
                    version.version(),
                    moderationApi.getInfo(id, version.version())
            );
        }
        return OrganizerEventMapper.toDetail(
                ownedEvent.event(),
                ownedEvent.versions(),
                moderationByVersion,
                eventService.lockedFields(id),
                participants(id),
                registrations(id)
        );
    }

    private List<OrganizerEventDetailResponse.Participant> participants(String eventId) {
        return participationApi.participantsByEvent(eventId).stream()
                .map(participant -> new OrganizerEventDetailResponse.Participant(
                        participant.participationId(),
                        participant.userId(),
                        displayName(participant.userId()),
                        participant.status(),
                        rewardApi.accruedForEvent(eventId, participant.userId()),
                        participant.createdAt()
                ))
                .toList();
    }

    private List<OrganizerEventDetailResponse.Registration> registrations(String eventId) {
        return participationApi.registrationsByEvent(eventId).stream()
                .map(registration -> new OrganizerEventDetailResponse.Registration(
                        registration.registrationId(),
                        registration.userId(),
                        displayName(registration.userId()),
                        registration.status(),
                        registration.registeredAt()
                ))
                .toList();
    }

    private String displayName(String userId) {
        return identityApi.findByLogin(userId)
                .map(CurrentUser::displayName)
                .orElse(userId);
    }

    private static EventVersionDraft toDraft(EventUpsertRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Тело запроса обязательно");
        }
        try {
            List<SurveyQuestion> questions = request.surveyQuestions() == null
                    ? null
                    : request.surveyQuestions().stream()
                            .map(OrganizerEventController::toQuestion)
                            .toList();
            return new EventVersionDraft(
                    request.title(),
                    request.description(),
                    request.imageUrl(),
                    request.points(),
                    request.startsAt(),
                    request.endsAt(),
                    request.verificationType(),
                    questions,
                    request.slots(),
                    request.secretWord()
            );
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, exception.getMessage());
        }
    }

    private static SurveyQuestion toQuestion(EventUpsertRequest.SurveyQuestionRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("surveyQuestions не должен содержать null");
        }
        List<SurveyOption> options = request.options() == null ? null : request.options().stream()
                .map(option -> {
                    if (option == null) {
                        throw new IllegalArgumentException("options не должен содержать null");
                    }
                    return new SurveyOption(option.id(), option.text());
                })
                .toList();
        return new SurveyQuestion(
                request.id(),
                request.text(),
                request.type(),
                options,
                Boolean.TRUE.equals(request.required())
        );
    }
}
