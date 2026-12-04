package ru.kazan.citythanks.moderation.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.reward.domain.Reward;
import ru.kazan.citythanks.reward.domain.RewardType;
import ru.kazan.citythanks.reward.domain.port.PromoCodePoolRepository;
import ru.kazan.citythanks.reward.domain.port.RewardRepository;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ModerationRevokeApiTest {

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @Autowired
    private RewardRepository rewardRepository;

    @Autowired
    private PromoCodePoolRepository promoCodePoolRepository;

    @BeforeEach
    void setUp() {
        when(moderationAgent.assess(any())).thenReturn(new AgentResponse(
                "ALLOW",
                "Вопросов нет",
                "Нарушений не найдено",
                List.of(),
                null
        ));
        rewardRepository.save(new Reward(
                "rew-1", "Промокод в кофейню", RewardType.PROMO_CODE, 20, 5, "Кофе"));
        promoCodePoolRepository.addCodes("rew-1", List.of("KZN-COFFEE-01"));
    }

    @Test
    void revokeRequiresPointsPolicyAndKeepPreservesBalance() throws Exception {
        String eventId = createPublishedSurveyWithParticipation("Опрос для KEEP", 25);

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Нарушение правил"}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "Для отзыва мероприятия с начисленными баллами укажите pointsPolicy"));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Нарушение правил","pointsPolicy":"KEEP"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.pointsPolicy").value("KEEP"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(25));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isNotFound());
    }

    @Test
    void revokeMakesBalanceNegativeAndBlocksRedemption() throws Exception {
        String eventId = createPublishedSurveyWithParticipation("Опрос для REVOKE", 25);

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Отзыв","pointsPolicy":"REVOKE"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.pointsPolicy").value("REVOKE"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(-20));

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem").header("X-Demo-User", RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_POINTS"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries", hasSize(3)))
                .andExpect(jsonPath("$.entries[0].type").value("REVOCATION"))
                .andExpect(jsonPath("$.entries[0].amount").value(-25));
    }

    @Test
    void allowAfterRevokeDoesNotAccrueAgainAndHistoryKeepsAllDecisions() throws Exception {
        String eventId = createPublishedSurveyWithParticipation("Опрос для повторного ALLOW", 25);

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Отзыв","pointsPolicy":"REVOKE"}
                        """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"))
                .andExpect(jsonPath("$.decisionHistory[?(@.source == 'MODERATOR')]", hasSize(3)));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myParticipationStatus").value("AUTO_ACCEPTED"));
    }

    private String createPublishedSurveyWithParticipation(String title, int points) throws Exception {
        Instant startsAt = Instant.now().minusSeconds(120);
        Instant endsAt = Instant.now().plusSeconds(3600);
        String eventId = createPublishedEvent(surveyPayload(title, points, startsAt, endsAt));

        mockMvc.perform(post("/api/v1/events/{id}/survey-submissions", eventId)
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsAccrued").value(points));
        return eventId;
    }

    private String createPublishedEvent(String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        String eventId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        awaitStatus(eventId, "PENDING_MODERATION");
        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"));
        return eventId;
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

    private static String surveyPayload(String title, int points, Instant startsAt, Instant endsAt) {
        return """
                {
                  "title": "%s",
                  "description": "Описание опроса",
                  "points": %d,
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
                """.formatted(title, points, iso(startsAt), iso(endsAt));
    }

    private static String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }
}
