package ru.kazan.citythanks.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Коды ошибок из docs/API.md и их HTTP-статусы.
 */
public enum ErrorCode {

    BAD_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),

    CONFLICT(HttpStatus.CONFLICT),
    VERSION_MISMATCH(HttpStatus.CONFLICT),
    EVENT_CHECKING(HttpStatus.CONFLICT),
    FIELD_LOCKED(HttpStatus.CONFLICT),
    ALREADY_PARTICIPATED(HttpStatus.CONFLICT),
    NO_SLOTS(HttpStatus.CONFLICT),
    INSUFFICIENT_POINTS(HttpStatus.CONFLICT),
    OUT_OF_STOCK(HttpStatus.CONFLICT),

    VALIDATION_ERROR(HttpStatus.UNPROCESSABLE_ENTITY),
    WINDOW_CLOSED(HttpStatus.UNPROCESSABLE_ENTITY),
    INCOMPLETE_SURVEY(HttpStatus.UNPROCESSABLE_ENTITY),
    INVALID_SECRET_WORD(HttpStatus.UNPROCESSABLE_ENTITY),
    NOT_REGISTERED(HttpStatus.UNPROCESSABLE_ENTITY),
    WALK_IN_CLOSED(HttpStatus.UNPROCESSABLE_ENTITY),
    QR_TOKEN_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
