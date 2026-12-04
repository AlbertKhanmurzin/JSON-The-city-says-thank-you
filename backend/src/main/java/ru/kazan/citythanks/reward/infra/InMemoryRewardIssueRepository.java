package ru.kazan.citythanks.reward.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.reward.domain.RewardIssue;
import ru.kazan.citythanks.reward.domain.port.RewardIssueRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Repository
public class InMemoryRewardIssueRepository implements RewardIssueRepository {

    private final Map<String, RewardIssue> issuesByIdempotencyKey = new ConcurrentHashMap<>();
    private final List<RewardIssue> issues = new CopyOnWriteArrayList<>();

    @Override
    public RewardIssue save(RewardIssue issue) {
        issuesByIdempotencyKey.put(issue.idempotencyKey(), issue);
        issues.add(issue);
        return issue;
    }

    @Override
    public Optional<RewardIssue> findByIdempotencyKey(String idempotencyKey) {
        return Optional.ofNullable(issuesByIdempotencyKey.get(idempotencyKey));
    }

    @Override
    public List<RewardIssue> findByUserId(String userId) {
        return issues.stream()
                .filter(issue -> issue.userId().equals(userId))
                .toList();
    }
}
