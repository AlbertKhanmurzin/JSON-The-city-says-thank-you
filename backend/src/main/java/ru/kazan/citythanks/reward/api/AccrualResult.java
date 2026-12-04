package ru.kazan.citythanks.reward.api;

/**
 * Результат идемпотентного начисления: создана ли новая запись и баланс после операции.
 */
public record AccrualResult(
        LedgerEntryView entry,
        int balance,
        boolean created
) {
}
