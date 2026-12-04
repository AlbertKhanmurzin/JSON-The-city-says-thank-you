package ru.kazan.citythanks.moderation.domain.agent;

import java.util.Objects;

public class ModerationAgentException extends RuntimeException {

    public enum Reason {
        UNAVAILABLE,
        TIMEOUT
    }

    private final Reason reason;

    private ModerationAgentException(Reason reason, String message) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public static ModerationAgentException unavailable(String message) {
        return new ModerationAgentException(Reason.UNAVAILABLE, message);
    }

    public static ModerationAgentException timeout(String message) {
        return new ModerationAgentException(Reason.TIMEOUT, message);
    }

    public Reason reason() {
        return reason;
    }
}
