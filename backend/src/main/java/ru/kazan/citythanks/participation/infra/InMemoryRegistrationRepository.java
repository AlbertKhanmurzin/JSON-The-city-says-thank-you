package ru.kazan.citythanks.participation.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.participation.domain.Registration;
import ru.kazan.citythanks.participation.domain.port.RegistrationRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryRegistrationRepository implements RegistrationRepository {

    private final Map<String, Registration> registrationsByKey = new ConcurrentHashMap<>();

    @Override
    public Registration save(Registration registration) {
        registrationsByKey.put(key(registration.eventId(), registration.userId()), registration);
        return registration;
    }

    @Override
    public Optional<Registration> findByEventIdAndUserId(String eventId, String userId) {
        return Optional.ofNullable(registrationsByKey.get(key(eventId, userId)));
    }

    @Override
    public List<Registration> findByEventId(String eventId) {
        return registrationsByKey.values().stream()
                .filter(registration -> registration.eventId().equals(eventId))
                .toList();
    }

    @Override
    public List<Registration> findByUserId(String userId) {
        return registrationsByKey.values().stream()
                .filter(registration -> registration.userId().equals(userId))
                .toList();
    }

    private static String key(String eventId, String userId) {
        return eventId + ":" + userId;
    }
}
