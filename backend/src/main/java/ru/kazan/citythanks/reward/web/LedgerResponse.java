package ru.kazan.citythanks.reward.web;

import ru.kazan.citythanks.reward.api.LedgerEntryView;

import java.util.List;

public record LedgerResponse(
        int balance,
        List<LedgerEntryView> entries
) {

    public LedgerResponse {
        entries = List.copyOf(entries);
    }
}
