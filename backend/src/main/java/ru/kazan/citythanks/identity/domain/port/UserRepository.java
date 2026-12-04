package ru.kazan.citythanks.identity.domain.port;

import ru.kazan.citythanks.identity.domain.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {

    Optional<User> findByLogin(String login);

    List<User> findAll();
}
