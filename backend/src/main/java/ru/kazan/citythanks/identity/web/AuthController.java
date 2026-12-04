package ru.kazan.citythanks.identity.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.DemoUserInfo;
import ru.kazan.citythanks.identity.api.IdentityApi;
import ru.kazan.citythanks.identity.domain.UserLimits;
import ru.kazan.citythanks.reward.api.RewardApi;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final IdentityApi identityApi;
    private final CurrentUserProvider currentUserProvider;
    private final RewardApi rewardApi;

    public AuthController(
            IdentityApi identityApi,
            CurrentUserProvider currentUserProvider,
            RewardApi rewardApi
    ) {
        this.identityApi = identityApi;
        this.currentUserProvider = currentUserProvider;
        this.rewardApi = rewardApi;
    }

    @GetMapping("/demo-users")
    public List<DemoUserInfo> demoUsers() {
        return identityApi.demoUsers();
    }

    @GetMapping("/me")
    public CurrentUserResponse me() {
        CurrentUser user = currentUserProvider.currentUser();
        return new CurrentUserResponse(
                user.login(),
                user.displayName(),
                user.role(),
                user.permissions(),
                rewardApi.balance(user.id()),
                new UserLimits(user.maxPointsPerEvent(), user.maxEventsPerDay())
        );
    }

    public record CurrentUserResponse(
            String login,
            String displayName,
            String role,
            List<String> permissions,
            int balance,
            UserLimits limits
    ) {
    }
}
