package ru.kazan.citythanks.reward.infra;

import org.springframework.stereotype.Repository;
import ru.kazan.citythanks.reward.domain.port.PromoCodePoolRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

@Repository
public class InMemoryPromoCodePoolRepository implements PromoCodePoolRepository {

    private final Map<String, Queue<String>> codesByReward = new ConcurrentHashMap<>();

    @Override
    public void addCodes(String rewardId, List<String> codes) {
        Queue<String> pool = codesByReward.computeIfAbsent(rewardId, key -> new ConcurrentLinkedQueue<>());
        pool.addAll(codes);
    }

    @Override
    public Optional<String> takeCode(String rewardId) {
        Queue<String> pool = codesByReward.get(rewardId);
        return pool == null ? Optional.empty() : Optional.ofNullable(pool.poll());
    }
}
