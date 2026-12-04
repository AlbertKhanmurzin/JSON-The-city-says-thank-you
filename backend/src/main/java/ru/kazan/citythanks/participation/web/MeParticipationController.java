package ru.kazan.citythanks.participation.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.participation.api.ParticipationApi;
import ru.kazan.citythanks.participation.api.ParticipantInfo;
import ru.kazan.citythanks.participation.api.RegistrationInfo;
import ru.kazan.citythanks.reward.api.RewardApi;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me")
public class MeParticipationController {

    private final ParticipationApi participationApi;
    private final EventApi eventApi;
    private final RewardApi rewardApi;
    private final CurrentUserProvider currentUserProvider;

    public MeParticipationController(
            ParticipationApi participationApi,
            EventApi eventApi,
            RewardApi rewardApi,
            CurrentUserProvider currentUserProvider
    ) {
        this.participationApi = participationApi;
        this.eventApi = eventApi;
        this.rewardApi = rewardApi;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/participations")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public MyParticipationsResponse participations() {
        CurrentUser resident = currentUserProvider.currentUser();

        List<MyParticipationsResponse.RegistrationItem> registrations =
                participationApi.registrationsByUser(resident.id()).stream()
                        .sorted(Comparator.comparing(RegistrationInfo::registeredAt))
                        .map(registration -> new MyParticipationsResponse.RegistrationItem(
                                registration.registrationId(),
                                registration.eventId(),
                                eventTitle(registration.eventId(), null),
                                registration.status(),
                                registration.registeredAt(),
                                registration.cancelledAt(),
                                registration.checkedInAt()
                        ))
                        .toList();

        List<MyParticipationsResponse.ParticipationItem> participations =
                participationApi.participationsByUser(resident.id()).stream()
                        .sorted(Comparator.comparing(ParticipantInfo::createdAt))
                        .map(participation -> new MyParticipationsResponse.ParticipationItem(
                                participation.participationId(),
                                participation.eventId(),
                                eventTitle(participation.eventId(), participation.eventVersion()),
                                participation.eventVersion(),
                                participation.status(),
                                rewardApi.accruedForEvent(participation.eventId(), resident.id()),
                                participation.createdAt()
                        ))
                        .toList();

        return new MyParticipationsResponse(registrations, participations);
    }

    private String eventTitle(String eventId, Integer version) {
        EventView event = eventApi.findEvent(eventId).orElse(null);
        if (event == null) {
            return "";
        }
        int versionNumber = version == null ? event.currentVersion() : version;
        return eventApi.findVersion(eventId, versionNumber)
                .map(versionView -> versionView.title())
                .orElse("");
    }
}
