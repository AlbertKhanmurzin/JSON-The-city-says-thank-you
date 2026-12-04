package ru.kazan.citythanks.participation.domain.port;

import ru.kazan.citythanks.participation.domain.Registration;

import java.util.List;
import java.util.Optional;

public interface RegistrationRepository {

    Registration save(Registration registration);

    Optional<Registration> findByEventIdAndUserId(String eventId, String userId);

    List<Registration> findByEventId(String eventId);

    List<Registration> findByUserId(String userId);
}
