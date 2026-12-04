package ru.kazan.citythanks.reward.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.reward.domain.Reward;
import ru.kazan.citythanks.reward.domain.port.RewardRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryRewardRepository implements RewardRepository {

    private final Map<String, Reward> rewards = new ConcurrentHashMap<>();

    @Override
    public Reward save(Reward reward) {
        rewards.put(reward.id(), reward);
        return reward;
    }

    @Override
    public Optional<Reward> findById(String rewardId) {
        return Optional.ofNullable(rewards.get(rewardId));
    }

    @Override
    public List<Reward> findAll() {
        return rewards.values().stream()
                .sorted(Comparator.comparing(Reward::id))
                .toList();
    }
}
