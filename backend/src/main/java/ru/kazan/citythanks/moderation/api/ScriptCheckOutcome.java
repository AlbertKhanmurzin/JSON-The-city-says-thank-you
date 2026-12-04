package ru.kazan.citythanks.moderation.api;

import ru.kazan.citythanks.moderation.domain.CheckResult;
import ru.kazan.citythanks.moderation.domain.CheckStatus;

import java.util.List;

public record ScriptCheckOutcome(List<CheckResult> results, List<CheckResult> failures) {

    public ScriptCheckOutcome {
        results = List.copyOf(results);
        failures = List.copyOf(failures);
    }

    public boolean allPassed() {
        return failures.isEmpty();
    }

    public static ScriptCheckOutcome from(List<CheckResult> results) {
        List<CheckResult> failures = results.stream()
                .filter(result -> result.status() == CheckStatus.FAIL)
                .toList();
        return new ScriptCheckOutcome(results, failures);
    }
}
