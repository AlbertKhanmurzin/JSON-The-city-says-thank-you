package ru.kazan.citythanks.reward.web;

import ru.kazan.citythanks.reward.api.RewardIssueView;

import java.util.List;

public record MyRewardsResponse(List<RewardIssueView> items) {

    public MyRewardsResponse {
        items = List.copyOf(items);
    }
}
