package ru.kazan.citythanks.identity.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.identity.domain.Role;
import ru.kazan.citythanks.identity.domain.User;
import ru.kazan.citythanks.identity.domain.UserLimits;
import ru.kazan.citythanks.identity.domain.port.UserRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class InMemoryUserRepository implements UserRepository {

    private final Map<String, User> users = new LinkedHashMap<>();

    public InMemoryUserRepository() {
        seedUsers().forEach(user -> users.put(user.login(), user));
    }

    @Override
    public Optional<User> findByLogin(String login) {
        return Optional.ofNullable(users.get(login));
    }

    @Override
    public List<User> findAll() {
        return List.copyOf(users.values());
    }

    private static List<User> seedUsers() {
        return List.of(
                new User("resident", "resident", "Айгуль", Role.RESIDENT, UserLimits.defaults()),
                new User("resident2", "resident2", "Марат", Role.RESIDENT, UserLimits.defaults()),
                new User("resident3", "resident3", "Диляра", Role.RESIDENT, UserLimits.defaults()),
                new User("organizer", "organizer", "Ренат", Role.ORGANIZER, UserLimits.defaults()),
                new User("moderator", "moderator", "Эльвира", Role.MODERATOR, UserLimits.defaults())
        );
    }
}
