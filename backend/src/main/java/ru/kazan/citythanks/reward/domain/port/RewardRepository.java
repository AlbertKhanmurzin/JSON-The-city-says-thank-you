package ru.kazan.citythanks.reward.domain.port;

import ru.kazan.citythanks.reward.domain.Reward;

import java.util.List;
import java.util.Optional;

public interface RewardRepository {

    Reward save(Reward reward);

    Optional<Reward> findById(String rewardId);

    List<Reward> findAll();
}
