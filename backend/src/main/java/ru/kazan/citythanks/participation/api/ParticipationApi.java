package ru.kazan.citythanks.participation.api;

import java.util.List;
import java.util.Optional;

/**
 * Публичный запрос модуля участия, нужный другим модулям.
 */
public interface ParticipationApi {

    boolean hasParticipations(String eventId);

    boolean hasRegistrations(String eventId);

    int countParticipations(String eventId);

    int countRegistrations(String eventId);

    Optional<String> participationStatus(String eventId, String userId);

    Optional<String> registrationStatus(String eventId, String userId);

    List<ParticipantInfo> participantsByEvent(String eventId);

    List<ParticipantInfo> participationsByUser(String userId);

    List<RegistrationInfo> registrationsByEvent(String eventId);

    List<RegistrationInfo> registrationsByUser(String userId);
}
