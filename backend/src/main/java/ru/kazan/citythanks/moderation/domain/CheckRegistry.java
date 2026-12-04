package ru.kazan.citythanks.moderation.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class CheckRegistry {

    private final List<Check> checks;

    public CheckRegistry(List<Check> checks) {
        Objects.requireNonNull(checks, "checks");
        Set<String> codes = new HashSet<>();
        for (Check check : checks) {
            Objects.requireNonNull(check, "check");
            if (!codes.add(check.code())) {
                throw new IllegalArgumentException("Дублирующийся код проверки: " + check.code());
            }
        }
        this.checks = List.copyOf(checks);
    }

    public List<CheckResult> run(CheckContext context) {
        Objects.requireNonNull(context, "context");
        return checks.stream()
                .map(check -> check.run(context))
                .toList();
    }
}
