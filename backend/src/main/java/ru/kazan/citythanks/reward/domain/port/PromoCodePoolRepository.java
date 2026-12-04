package ru.kazan.citythanks.reward.domain.port;

import java.util.List;
import java.util.Optional;

/**
 * Пул промокодов по наградам. Код извлекается один раз.
 */
public interface PromoCodePoolRepository {

    void addCodes(String rewardId, List<String> codes);

    Optional<String> takeCode(String rewardId);
}
