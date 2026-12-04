package ru.kazan.citythanks.reward.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.reward.api.RedeemResult;
import ru.kazan.citythanks.reward.api.RewardApi;
import ru.kazan.citythanks.reward.api.RewardView;
import ru.kazan.citythanks.shared.web.PageResponse;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class RewardController {

    private final RewardApi rewardApi;
    private final CurrentUserProvider currentUserProvider;

    public RewardController(RewardApi rewardApi, CurrentUserProvider currentUserProvider) {
        this.rewardApi = rewardApi;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/rewards")
    @RequirePermission(Permissions.CATALOG_VIEW)
    public PageResponse<RewardView> rewards(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<RewardView> all = rewardApi.rewards();
        int fromIndex = Math.min(safePage * safeSize, all.size());
        int toIndex = Math.min(fromIndex + safeSize, all.size());
        return PageResponse.of(all.subList(fromIndex, toIndex), safePage, safeSize, all.size());
    }

    @PostMapping("/rewards/{id}/redeem")
    @RequirePermission(Permissions.REWARD_REDEEM)
    public RedeemResult redeem(
            @PathVariable String id,
            @RequestBody(required = false) RedeemRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerKey
    ) {
        CurrentUser resident = currentUserProvider.currentUser();
        String bodyKey = request == null ? null : request.idempotencyKey();
        String idempotencyKey = bodyKey == null || bodyKey.isBlank() ? headerKey : bodyKey;
        return rewardApi.redeem(id, resident.id(), idempotencyKey);
    }

    @GetMapping("/me/rewards")
    @RequirePermission(Permissions.REWARD_REDEEM)
    public MyRewardsResponse myRewards() {
        CurrentUser resident = currentUserProvider.currentUser();
        return new MyRewardsResponse(rewardApi.issues(resident.id()));
    }
}
