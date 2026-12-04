package ru.kazan.citythanks.reward.api;

import java.util.List;

public interface RewardApi {

    int balance(String userId);

    List<LedgerEntryView> ledger(String userId);

    /**
     * Начисленные баллы за мероприятие или 0, если начисления не было.
     */
    int accruedForEvent(String eventId, String userId);

    /**
     * Идемпотентное начисление баллов за участие в мероприятии с ключом accrual:{eventId}:{userId}.
     */
    AccrualResult accrueForEvent(String eventId, String userId, String participationId, int points);

    /**
     * Есть ли по мероприятию хотя бы одно начисление баллов.
     */
    boolean hasEventAccruals(String eventId);

    /**
     * Изъятие начисленных за мероприятие баллов у перечисленных жителей.
     * Идемпотентно по ключу revocation:{eventId}:{userId}.
     */
    void revokeEventPoints(String eventId, List<String> userIds);

    List<RewardView> rewards();

    List<RewardIssueView> issues(String userId);

    RedeemResult redeem(String rewardId, String userId, String idempotencyKey);
}
