package ru.kazan.citythanks.shared.error;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2026-05-01T12:00:00Z");

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler(clock))
                .build();
    }

    @Test
    void returnsErrorResponseForApiException() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Мероприятие не найдено"))
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(jsonPath("$.timestamp").value("2026-05-01T12:00:00Z"));
    }

    @Test
    void returnsDetailsForBusinessValidationError() throws Exception {
        mockMvc.perform(get("/test/incomplete-survey"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INCOMPLETE_SURVEY"))
                .andExpect(jsonPath("$.message").value("Ответьте на все обязательные вопросы"))
                .andExpect(jsonPath("$.details.missingQuestionIds[0]").value("q2"))
                .andExpect(jsonPath("$.timestamp").value("2026-05-01T12:00:00Z"));
    }

    @Test
    void returnsBadRequestForInvalidQueryParameter() throws Exception {
        mockMvc.perform(get("/test/number").param("value", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Некорректный параметр запроса: value"))
                .andExpect(jsonPath("$.timestamp").value("2026-05-01T12:00:00Z"));
    }

    @Test
    void returnsInternalErrorForUnexpectedException() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера"))
                .andExpect(jsonPath("$.timestamp").value("2026-05-01T12:00:00Z"));
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw ApiException.notFound("Мероприятие не найдено");
        }

        @GetMapping("/test/incomplete-survey")
        void incompleteSurvey() {
            throw ApiException.validation(
                    ErrorCode.INCOMPLETE_SURVEY,
                    "Ответьте на все обязательные вопросы",
                    Map.of("missingQuestionIds", List.of("q2"))
            );
        }

        @GetMapping("/test/number")
        int number(@RequestParam int value) {
            return value;
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new IllegalStateException("boom");
        }
    }
}
