package ru.kazan.citythanks.identity.api;

import java.util.List;
import java.util.Optional;

public interface IdentityApi {

    List<DemoUserInfo> demoUsers();

    Optional<CurrentUser> findByLogin(String login);

    CurrentUser requireByLogin(String login);
}
