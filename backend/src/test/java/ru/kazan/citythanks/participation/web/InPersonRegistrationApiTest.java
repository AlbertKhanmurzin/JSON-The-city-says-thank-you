package ru.kazan.citythanks.participation.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.support.MutableClock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(InPersonRegistrationApiTest.ClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class InPersonRegistrationApiTest {

    private static final Instant BASE = Instant.parse("2026-06-01T10:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";
    private static final String RESIDENT2 = "resident2";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @BeforeEach
    void setUp() {
        CLOCK.setInstant(BASE);
        when(moderationAgent.assess(any())).thenReturn(new AgentResponse(
                "ALLOW",
                "Вопросов нет",
                "Нарушений не найдено",
                List.of(),
                null
        ));
    }

    @Test
    void secretWordRegistrationWorksUntilFirstHourAndCancellationUsesSameWindow() throws Exception {
        Instant startsAt = BASE.plus(Duration.ofMinutes(10));
        String eventId = createPublished(secretWordPayload(
                "Викторина с записью",
                startsAt,
                startsAt.plus(Duration.ofHours(4)),
                2
        ));

        MvcResult firstRegistration = mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationId", startsWith("reg-")))
                .andExpect(jsonPath("$.status").value("REGISTERED"))
                .andReturn();
        String registrationId = JsonPath.read(
                firstRegistration.getResponse().getContentAsString(),
                "$.registrationId"
        );

        CLOCK.setInstant(startsAt.plus(Duration.ofMinutes(30)));
        mockMvc.perform(cancel(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationId").value(registrationId))
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        CLOCK.setInstant(startsAt.plus(Duration.ofHours(1)));
        mockMvc.perform(cancel(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        CLOCK.advance(Duration.ofSeconds(1));
        mockMvc.perform(cancel(eventId, RESIDENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WINDOW_CLOSED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRegistrationStatus").value("REGISTERED"))
                .andExpect(jsonPath("$.registrationWindowOpen").value(false))
                .andExpect(jsonPath("$.registrationOpen").value(false));
    }

    @Test
    void secretWordRegistrationChecksCapacityAndDoesNotAccruePoints() throws Exception {
        Instant startsAt = BASE.minus(Duration.ofMinutes(2));
        String eventId = createPublished(secretWordPayload(
                "Викторина без мест",
                startsAt,
                BASE.plus(Duration.ofHours(4)),
                1
        ));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slotsAvailable").value(0))
                .andExpect(jsonPath("$.registrationWindowOpen").value(true))
                .andExpect(jsonPath("$.registrationOpen").value(false))
                .andExpect(jsonPath("$.secretWord").doesNotExist());

        mockMvc.perform(register(eventId, RESIDENT2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_SLOTS"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(post("/api/v1/events/{id}/secret-word-submissions", eventId)
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"secretWord":"КАЗАНЬ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsAccrued").value(5))
                .andExpect(jsonPath("$.newBalance").value(5));
    }

    @Test
    void registrationRejectsSurveyAndClosesAtEndOfShortEvent() throws Exception {
        String surveyId = createPublished(surveyPayload(
                "Опрос без записи",
                BASE.minus(Duration.ofMinutes(2)),
                BASE.plus(Duration.ofHours(4))
        ));

        mockMvc.perform(register(surveyId, RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Мероприятие не поддерживает запись"));

        Instant startsAt = BASE.minus(Duration.ofMinutes(2));
        String secretWordId = createPublished(secretWordPayload(
                "Короткая викторина",
                startsAt,
                BASE.plus(Duration.ofMinutes(20)),
                5
        ));

        mockMvc.perform(register(secretWordId, RESIDENT))
                .andExpect(status().isOk());

        CLOCK.advance(Duration.ofMinutes(21));
        mockMvc.perform(register(secretWordId, RESIDENT2))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WINDOW_CLOSED"));
    }

    @Test
    void qrRegistrationAndCancellationAreAllowedDuringFirstHour() throws Exception {
        Instant startsAt = BASE.minus(Duration.ofMinutes(2));
        String eventId = createPublished(qrPayload(
                "Субботник с записью после начала",
                startsAt,
                BASE.plus(Duration.ofHours(4)),
                5
        ));

        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slotsAvailable").value(4))
                .andExpect(jsonPath("$.registrationWindowOpen").value(true))
                .andExpect(jsonPath("$.registrationOpen").value(false));

        mockMvc.perform(cancel(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slotsAvailable").value(5))
                .andExpect(jsonPath("$.registrationOpen").value(true));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder register(
            String eventId,
            String user
    ) {
        return post("/api/v1/events/{id}/registrations", eventId)
                .header("X-Demo-User", user);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder cancel(
            String eventId,
            String user
    ) {
        return delete("/api/v1/events/{id}/registrations/me", eventId)
                .header("X-Demo-User", user);
    }

    private String createPublished(String payload) throws Exception {
        String eventId = createPending(payload);
        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", MODERATOR)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"expectedVersion":1,"verdict":"ALLOW"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"));
        return eventId;
    }

    private String createPending(String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        String eventId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        awaitStatus(eventId, "PENDING_MODERATION");
        return eventId;
    }

    private void awaitStatus(String eventId, String expectedStatus) throws Exception {
        String lastBody = null;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            MvcResult result = mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId)
                            .header("X-Demo-User", ORGANIZER))
                    .andExpect(status().isOk())
                    .andReturn();
            lastBody = result.getResponse().getContentAsString();
            if (expectedStatus.equals(JsonPath.read(lastBody, "$.status"))) {
                return;
            }
            Thread.sleep(20);
        }
        fail("Не дождались статуса " + expectedStatus + ", последний ответ: " + lastBody);
    }

    private static String secretWordPayload(String title, Instant startsAt, Instant endsAt, int slots) {
        return """
                {
                  "title": "%s",
                  "description": "Секретное слово объявят на месте",
                  "points": 5,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "SECRET_WORD",
                  "slots": %d,
                  "secretWord": "КАЗАНЬ"
                }
                """.formatted(title, iso(startsAt), iso(endsAt), slots);
    }

    private static String qrPayload(String title, Instant startsAt, Instant endsAt, int slots) {
        return """
                {
                  "title": "%s",
                  "description": "Уборка территории",
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": %d
                }
                """.formatted(title, iso(startsAt), iso(endsAt), slots);
    }

    private static String surveyPayload(String title, Instant startsAt, Instant endsAt) {
        return """
                {
                  "title": "%s",
                  "description": "Городской опрос",
                  "points": 5,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "SURVEY",
                  "surveyQuestions": [
                    {
                      "id": "q1",
                      "text": "Что обновить?",
                      "type": "SINGLE_CHOICE",
                      "required": true,
                      "options": [
                        {"id": "opt1", "text": "Освещение"},
                        {"id": "opt2", "text": "Скамейки"}
                      ]
                    }
                  ]
                }
                """.formatted(title, iso(startsAt), iso(endsAt));
    }

    private static String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }

    @TestConfiguration
    static class ClockConfig {

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
