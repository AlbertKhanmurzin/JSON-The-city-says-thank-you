package ru.kazan.citythanks.moderation.domain;

import java.util.Objects;

public record CheckResult(String code, CheckStatus status, String message) {

    public CheckResult {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(message, "message");
    }

    public static CheckResult pass(String code) {
        return new CheckResult(code, CheckStatus.PASS, "OK");
    }

    public static CheckResult fail(String code, String message) {
        return new CheckResult(code, CheckStatus.FAIL, message);
    }
}
