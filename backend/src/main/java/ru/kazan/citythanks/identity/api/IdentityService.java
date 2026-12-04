package ru.kazan.citythanks.identity.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.identity.domain.User;
import ru.kazan.citythanks.identity.domain.port.UserRepository;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.util.List;
import java.util.Optional;

@Service
public class IdentityService implements IdentityApi {

    private final UserRepository userRepository;

    public IdentityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public List<DemoUserInfo> demoUsers() {
        return userRepository.findAll().stream()
                .map(user -> new DemoUserInfo(user.login(), user.displayName(), user.role().name()))
                .toList();
    }

    @Override
    public Optional<CurrentUser> findByLogin(String login) {
        if (login == null) {
            return Optional.empty();
        }
        return userRepository.findByLogin(login).map(this::toCurrentUser);
    }

    @Override
    public CurrentUser requireByLogin(String login) {
        return findByLogin(login)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Пользователь не найден"));
    }

    private CurrentUser toCurrentUser(User user) {
        List<String> permissions = user.permissions().stream()
                .map(Enum::name)
                .toList();
        return new CurrentUser(
                user.id(),
                user.login(),
                user.displayName(),
                user.role().name(),
                permissions,
                user.limits().maxPointsPerEvent(),
                user.limits().maxEventsPerDay()
        );
    }
}
