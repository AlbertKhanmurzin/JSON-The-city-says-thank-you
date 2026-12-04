package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.participation.domain.Participation;
import ru.kazan.citythanks.participation.domain.Registration;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;
import ru.kazan.citythanks.participation.domain.port.RegistrationRepository;

import java.util.List;
import java.util.Optional;

@Service
public class ParticipationService implements ParticipationApi {

    private final ParticipationRepository participationRepository;
    private final RegistrationRepository registrationRepository;

    public ParticipationService(
            ParticipationRepository participationRepository,
            RegistrationRepository registrationRepository
    ) {
        this.participationRepository = participationRepository;
        this.registrationRepository = registrationRepository;
    }

    @Override
    public boolean hasParticipations(String eventId) {
        return !participationRepository.findByEventId(eventId).isEmpty();
    }

    @Override
    public boolean hasRegistrations(String eventId) {
        return registrationRepository.findByEventId(eventId).stream().anyMatch(Registration::isActive);
    }

    @Override
    public int countParticipations(String eventId) {
        return participationRepository.findByEventId(eventId).size();
    }

    @Override
    public int countRegistrations(String eventId) {
        return (int) registrationRepository.findByEventId(eventId).stream()
                .filter(Registration::isActive)
                .count();
    }

    @Override
    public Optional<String> participationStatus(String eventId, String userId) {
        return participationRepository.findByEventIdAndUserId(eventId, userId)
                .map(Participation::status)
                .map(Enum::name);
    }

    @Override
    public Optional<String> registrationStatus(String eventId, String userId) {
        return registrationRepository.findByEventIdAndUserId(eventId, userId)
                .map(Registration::status)
                .map(Enum::name);
    }

    @Override
    public List<ParticipantInfo> participantsByEvent(String eventId) {
        return participationRepository.findByEventId(eventId).stream()
                .map(ParticipationService::toInfo)
                .toList();
    }

    @Override
    public List<ParticipantInfo> participationsByUser(String userId) {
        return participationRepository.findByUserId(userId).stream()
                .map(ParticipationService::toInfo)
                .toList();
    }

    @Override
    public List<RegistrationInfo> registrationsByEvent(String eventId) {
        return registrationRepository.findByEventId(eventId).stream()
                .map(ParticipationService::toInfo)
                .toList();
    }

    @Override
    public List<RegistrationInfo> registrationsByUser(String userId) {
        return registrationRepository.findByUserId(userId).stream()
                .map(ParticipationService::toInfo)
                .toList();
    }

    private static ParticipantInfo toInfo(Participation participation) {
        return new ParticipantInfo(
                participation.id(),
                participation.eventId(),
                participation.userId(),
                participation.status().name(),
                participation.eventVersion(),
                participation.createdAt()
        );
    }

    private static RegistrationInfo toInfo(Registration registration) {
        return new RegistrationInfo(
                registration.id(),
                registration.eventId(),
                registration.userId(),
                registration.status().name(),
                registration.registeredAt(),
                registration.cancelledAt(),
                registration.checkedInAt()
        );
    }
}
