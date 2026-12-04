package ru.kazan.citythanks.demo;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.support.MutableClock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Import(DemoScenarioE2ETest.ClockConfig.class)
class DemoScenarioE2ETest {

    private static final Instant BASE = Instant.parse("2026-06-01T10:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";
    private static final String RESIDENT2 = "resident2";
    private static final String RESIDENT3 = "resident3";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventApi eventApi;

    @Test
    void fullDemoScenarioPasses() throws Exception {
        String surveyId = eventIdByTitle("Демо-опрос о благоустройстве");
        String qrRegisteredId = eventIdByTitle("Демо-субботник по записи");
        String qrWalkInId = eventIdByTitle("Демо-субботник walk-in");
        String secretWordId = eventIdByTitle("Демо-секретное слово");
        String reviewId = eventIdByTitle("Демо-заявка на проверку");

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[?(@.verificationType == 'SURVEY')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.verificationType == 'SECRET_WORD')]", hasSize(1)))
                .andExpect(jsonPath("$[*].imageUrl", hasItem("https://cdn.example.com/events/demo-cleanup.jpg")));

        // 1. Опрос: успешное прохождение и начисление баллов.
        mockMvc.perform(post("/api/v1/events/{id}/survey-submissions", surveyId)
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"answers":[
                                  {"questionId":"q1","selectedOptionIds":["opt1"]},
                                  {"questionId":"q2","selectedOptionIds":["opt3"]}
                                ]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.pointsAccrued").value(5))
                .andExpect(jsonPath("$.newBalance").value(30));

        // 2. Неполный опрос: 422 и ноль баллов.
        mockMvc.perform(post("/api/v1/events/{id}/survey-submissions", surveyId)
                        .header("X-Demo-User", RESIDENT2)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"answers":[]}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INCOMPLETE_SURVEY"))
                .andExpect(jsonPath("$.details.missingQuestionIds[0]").value("q1"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        // 3. QR по записи: запись, затем скан после начала.
        mockMvc.perform(post("/api/v1/events/{id}/registrations", qrRegisteredId)
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", qrRegisteredId)
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRegistrationStatus").value("REGISTERED"))
                .andExpect(jsonPath("$.slotsAvailable").value(9));

        String registeredQrToken = generateQrToken(qrRegisteredId);
        CLOCK.advance(Duration.ofMinutes(11));

        mockMvc.perform(checkIn(registeredQrToken, RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walkIn").value(false))
                .andExpect(jsonPath("$.pointsAccrued").value(25))
                .andExpect(jsonPath("$.newBalance").value(55));

        // 4. Walk-in на активном QR-мероприятии.
        String walkInToken = generateQrToken(qrWalkInId);
        mockMvc.perform(checkIn(walkInToken, RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walkIn").value(true))
                .andExpect(jsonPath("$.pointsAccrued").value(25))
                .andExpect(jsonPath("$.newBalance").value(25));

        // 5. Секретное слово: неверное и верное.
        mockMvc.perform(post("/api/v1/events/{id}/secret-word-submissions", secretWordId)
                        .header("X-Demo-User", RESIDENT3)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"secretWord":"НЕВЕРНО"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SECRET_WORD"));

        mockMvc.perform(post("/api/v1/events/{id}/secret-word-submissions", secretWordId)
                        .header("X-Demo-User", RESIDENT3)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"secretWord":"  казанЬ  "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsAccrued").value(5))
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", secretWordId).header("X-Demo-User", RESIDENT3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secretWord").doesNotExist());

        // 6. Провал скрипта: сразу DENY источника SCRIPT.
        String pastStartsAt = iso(CLOCK.instant().minus(Duration.ofHours(2)));
        String pastEndsAt = iso(CLOCK.instant().minus(Duration.ofHours(1)));
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Демо-провал скриптов",
                                  "description": "Даты в прошлом",
                                  "points": 10,
                                  "startsAt": "%s",
                                  "endsAt": "%s",
                                  "verificationType": "QR",
                                  "slots": 10
                                }
                                """.formatted(pastStartsAt, pastEndsAt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"))
                .andExpect(jsonPath("$.decisionSource").value("SCRIPT"))
                .andExpect(jsonPath("$.checkFailures", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.checkFailures[0].code").value("dates_not_in_past"));

        // 7. Возврат модератором → правка → ALLOW агента → ALLOW модератора → публикация.
        mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.currentVersionData.title == 'Демо-заявка на проверку')]", hasSize(1)));

        mockMvc.perform(decide(reviewId, """
                        {"expectedVersion":1,"verdict":"REVIEW","organizerComment":"Уточните описание"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("REVIEW"));

        EventVersionView reviewVersion = eventApi.findVersion(reviewId, 1).orElseThrow();
        mockMvc.perform(put("/api/v1/organizer/events/{id}", reviewId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Демо-заявка на проверку (исправлена)",
                                  "description": "Описание уточнено, точка сбора указана.",
                                  "points": 10,
                                  "startsAt": "%s",
                                  "endsAt": "%s",
                                  "verificationType": "QR",
                                  "slots": 10
                                }
                                """.formatted(iso(reviewVersion.startsAt()), iso(reviewVersion.endsAt()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2));

        awaitOrganizerStatus(reviewId, "PENDING_MODERATION");
        mockMvc.perform(decide(reviewId, """
                        {"expectedVersion":2,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", reviewId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Демо-заявка на проверку (исправлена)"));

        // 8. Обмен баллов на награду.
        mockMvc.perform(get("/api/v1/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(4)));

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"idempotencyKey":"demo-redeem-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PROMO_CODE"))
                .andExpect(jsonPath("$.code", startsWith("KZN-COFFEE-")))
                .andExpect(jsonPath("$.newBalance").value(30));

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"idempotencyKey":"demo-redeem-2"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(get("/api/v1/me/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)));

        // 9. Отзыв мероприятия с REVOKE: баланс уходит в минус и обмен блокируется.
        mockMvc.perform(decide(qrRegisteredId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Отзыв мероприятия","pointsPolicy":"REVOKE"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("DENY"))
                .andExpect(jsonPath("$.activeDecision.pointsPolicy").value("REVOKE"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(-20));

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_POINTS"));

        mockMvc.perform(decide(qrRegisteredId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(-20));
    }

    private String eventIdByTitle(String title) {
        for (EventView event : eventApi.findByOrganizer(ORGANIZER)) {
            String currentTitle = eventApi.findVersion(event.id(), event.currentVersion())
                    .map(EventVersionView::title)
                    .orElse("");
            if (title.equals(currentTitle)) {
                return event.id();
            }
        }
        throw new IllegalStateException("Демо-мероприятие не найдено: " + title);
    }

    private String generateQrToken(String eventId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events/{id}/qr-token", eventId)
                        .header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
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

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder decide(
            String eventId,
            String body
    ) {
        return post("/api/v1/moderation/events/{id}/decisions", eventId)
                .header("X-Demo-User", MODERATOR)
                .contentType(APPLICATION_JSON)
                .content(body);
    }

    private void awaitOrganizerStatus(String eventId, String expectedStatus) throws Exception {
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
