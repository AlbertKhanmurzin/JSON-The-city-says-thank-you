package ru.kazan.citythanks.reward.domain.port;

import ru.kazan.citythanks.reward.domain.RewardIssue;

import java.util.List;
import java.util.Optional;

public interface RewardIssueRepository {

    RewardIssue save(RewardIssue issue);

    Optional<RewardIssue> findByIdempotencyKey(String idempotencyKey);

    List<RewardIssue> findByUserId(String userId);
}
