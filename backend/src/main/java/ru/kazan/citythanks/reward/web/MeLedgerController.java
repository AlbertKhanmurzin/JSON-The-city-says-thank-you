package ru.kazan.citythanks.reward.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.reward.api.RewardApi;

@RestController
@RequestMapping("/api/v1/me")
public class MeLedgerController {

    private final RewardApi rewardApi;
    private final CurrentUserProvider currentUserProvider;

    public MeLedgerController(RewardApi rewardApi, CurrentUserProvider currentUserProvider) {
        this.rewardApi = rewardApi;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/ledger")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public LedgerResponse ledger() {
        CurrentUser user = currentUserProvider.currentUser();
        return new LedgerResponse(rewardApi.balance(user.id()), rewardApi.ledger(user.id()));
    }
}
