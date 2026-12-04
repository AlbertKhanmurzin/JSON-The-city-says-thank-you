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
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(QrParticipationApiTest.ClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class QrParticipationApiTest {

    private static final Instant BASE = Instant.parse("2026-06-01T10:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";
    private static final String RESIDENT2 = "resident2";
    private static final String RESIDENT3 = "resident3";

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
    void registrationThenCheckInAccruesPointsAndShowsParticipants() throws Exception {
        Instant startsAt = BASE.plus(Duration.ofMinutes(10));
        String eventId = createPublishedQr("Субботник по записи", startsAt, startsAt.plus(Duration.ofMinutes(60)), 10);

        MvcResult registration = mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationId", startsWith("reg-")))
                .andExpect(jsonPath("$.status").value("REGISTERED"))
                .andReturn();
        String registrationId = JsonPath.read(registration.getResponse().getContentAsString(), "$.registrationId");

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRegistrationStatus").value("REGISTERED"))
                .andExpect(jsonPath("$.slotsAvailable").value(9))
                .andExpect(jsonPath("$.registrationOpen").value(false));

        String token = generateToken(eventId);
        CLOCK.advance(Duration.ofMinutes(11));

        mockMvc.perform(checkIn(token, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participationId", startsWith("part-")))
                .andExpect(jsonPath("$.status").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.walkIn").value(false))
                .andExpect(jsonPath("$.pointsAccrued").value(25))
                .andExpect(jsonPath("$.newBalance").value(25));

        mockMvc.perform(get("/api/v1/me/participations").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrations", hasSize(1)))
                .andExpect(jsonPath("$.registrations[0].registrationId").value(registrationId))
                .andExpect(jsonPath("$.registrations[0].eventTitle").value("Субботник по записи"))
                .andExpect(jsonPath("$.registrations[0].status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.registrations[0].checkedInAt").isString())
                .andExpect(jsonPath("$.participations", hasSize(1)))
                .andExpect(jsonPath("$.participations[0].eventTitle").value("Субботник по записи"))
                .andExpect(jsonPath("$.participations[0].pointsAccrued").value(25));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants", hasSize(1)))
                .andExpect(jsonPath("$.participants[0].userId").value(RESIDENT))
                .andExpect(jsonPath("$.participants[0].displayName").value("Айгуль"))
                .andExpect(jsonPath("$.participants[0].pointsAccrued").value(25))
                .andExpect(jsonPath("$.registrations", hasSize(1)))
                .andExpect(jsonPath("$.registrations[0].status").value("CHECKED_IN"));

        mockMvc.perform(checkIn(token, RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PARTICIPATED"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(25))
                .andExpect(jsonPath("$.entries", hasSize(1)));
    }

    @Test
    void cancellationAllowsRegistrationAgainAndRepeatedCancellationFails() throws Exception {
        Instant startsAt = BASE.plus(Duration.ofMinutes(10));
        String eventId = createPublishedQr("Субботник с отменой", startsAt, startsAt.plus(Duration.ofMinutes(60)), 10);

        MvcResult registration = mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andReturn();
        String registrationId = JsonPath.read(registration.getResponse().getContentAsString(), "$.registrationId");

        mockMvc.perform(delete("/api/v1/events/{id}/registrations/me", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationId").value(registrationId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRegistrationStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.registrationOpen").value(true));

        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationId").value(registrationId))
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        mockMvc.perform(delete("/api/v1/events/{id}/registrations/me", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/events/{id}/registrations/me", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NOT_REGISTERED"));
    }

    @Test
    void walkInIsAllowedIfMoreThanThirtyMinutesRemain() throws Exception {
        String eventId = createPublishedQr(
                "Субботник walk-in",
                BASE.minus(Duration.ofMinutes(2)),
                BASE.plus(Duration.ofMinutes(40)),
                10
        );
        String token = generateToken(eventId);

        mockMvc.perform(register(eventId, RESIDENT3))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WINDOW_CLOSED"));

        mockMvc.perform(checkIn(token, RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walkIn").value(true))
                .andExpect(jsonPath("$.pointsAccrued").value(25))
                .andExpect(jsonPath("$.newBalance").value(25));

        mockMvc.perform(get("/api/v1/me/participations").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrations[0].status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.registrations[0].checkedInAt").isString());
    }

    @Test
    void walkInIsRejectedWithinThirtyMinutesOfEnd() throws Exception {
        String eventId = createPublishedQr(
                "Субботник закрывается",
                BASE.minus(Duration.ofMinutes(2)),
                BASE.plus(Duration.ofMinutes(20)),
                10
        );
        String token = generateToken(eventId);

        mockMvc.perform(checkIn(token, RESIDENT2))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WALK_IN_CLOSED"))
                .andExpect(jsonPath("$.message").value("Запись закрыта"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void registrationFailsWhenSlotsAreExhausted() throws Exception {
        Instant startsAt = BASE.plus(Duration.ofMinutes(10));
        String eventId = createPublishedQr("Субботник без мест", startsAt, startsAt.plus(Duration.ofMinutes(60)), 1);

        mockMvc.perform(register(eventId, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        mockMvc.perform(register(eventId, RESIDENT2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_SLOTS"))
                .andExpect(jsonPath("$.message").value("Свободных мест нет"));
    }

    @Test
    void checkInIsBlockedWhenEventIsHiddenAfterEdit() throws Exception {
        Instant startsAt = BASE.minus(Duration.ofMinutes(2));
        Instant endsAt = BASE.plus(Duration.ofMinutes(40));
        String eventId = createPublishedQr("Субботник скрытый", startsAt, endsAt, 10);
        String token = generateToken(eventId);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник скрытый обновлён", startsAt, endsAt, 10)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2));

        mockMvc.perform(checkIn(token, RESIDENT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void regeneratedTokenRevokesPreviousOne() throws Exception {
        String eventId = createPublishedQr(
                "Субботник с токенами",
                BASE.minus(Duration.ofMinutes(2)),
                BASE.plus(Duration.ofMinutes(40)),
                10
        );
        String firstToken = generateToken(eventId);
        String secondToken = generateToken(eventId);

        mockMvc.perform(checkIn(firstToken, RESIDENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("QR_TOKEN_INVALID"));

        mockMvc.perform(checkIn(secondToken, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walkIn").value(true));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder register(
            String eventId,
            String user
    ) {
        return post("/api/v1/events/{id}/registrations", eventId)
                .header("X-Demo-User", user);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder checkIn(
            String token,
            String user
    ) {
        return post("/api/v1/qr/check-in")
                .header("X-Demo-User", user)
                .contentType(APPLICATION_JSON)
                .content("""
                        {"token":"%s"}
                        """.formatted(token));
    }

    private String generateToken(String eventId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events/{id}/qr-token", eventId)
                        .header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", startsWith("qr_" + eventId + "_")))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private String createPublishedQr(String title, Instant startsAt, Instant endsAt, int slots) throws Exception {
        String eventId = createPending(qrPayload(title, startsAt, endsAt, slots));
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

    private static String qrPayload(String title, Instant startsAt, Instant endsAt, int slots) {
        return """
                {
                  "title": "%s",
                  "description": "Уборка территории, инвентарь выдаём на месте.",
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": %d
                }
                """.formatted(title, iso(startsAt), iso(endsAt), slots);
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
