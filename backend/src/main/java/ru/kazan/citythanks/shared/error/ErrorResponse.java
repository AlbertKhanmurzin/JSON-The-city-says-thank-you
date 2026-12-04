package ru.kazan.citythanks.shared.error;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Единый формат ошибки API (docs/API.md, раздел 1).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String code,
        String message,
        Map<String, Object> details,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant timestamp
) {

    public static ErrorResponse of(ErrorCode code, String message, Map<String, Object> details, Instant timestamp) {
        Map<String, Object> payload = details == null || details.isEmpty() ? null : details;
        return new ErrorResponse(code.name(), message, payload, timestamp);
    }
}
