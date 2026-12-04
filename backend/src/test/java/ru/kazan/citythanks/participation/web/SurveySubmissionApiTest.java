package ru.kazan.citythanks.participation.web;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SurveySubmissionApiTest {

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";
    private static final String RESIDENT2 = "resident2";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @BeforeEach
    void setUpAgent() {
        when(moderationAgent.assess(any())).thenReturn(new AgentResponse(
                "ALLOW",
                "Вопросов нет",
                "Нарушений не найдено",
                List.of(),
                null
        ));
    }

    @Test
    void successfulSurveyCreatesParticipationAndAccruesPoints() throws Exception {
        String eventId = createPublishedSurvey(
                "Опрос о благоустройстве",
                5,
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                null
        );

        mockMvc.perform(submitSurvey(eventId, RESIDENT, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participationId", startsWith("part-")))
                .andExpect(jsonPath("$.status").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.pointsAccrued").value(5))
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(5))
                .andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].type").value("ACCRUAL"))
                .andExpect(jsonPath("$.entries[0].amount").value(5));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.badge").value("ACTIVE"))
                .andExpect(jsonPath("$.myParticipationStatus").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.participationOpen").value(false))
                .andExpect(jsonPath("$.surveyQuestions", hasSize(2)))
                .andExpect(jsonPath("$.secretWord").doesNotExist());

        mockMvc.perform(submitSurvey(eventId, RESIDENT, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PARTICIPATED"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(5))
                .andExpect(jsonPath("$.entries", hasSize(1)));
    }

    @Test
    void missingRequiredAnswerReturnsIncompleteSurveyWithoutPoints() throws Exception {
        String eventId = createPublishedSurvey(
                "Опрос с обязательным вопросом",
                5,
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                null
        );

        mockMvc.perform(submitSurvey(eventId, RESIDENT2, """
                        {"answers":[{"questionId":"q2","selectedOptionIds":["opt3"]}]}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INCOMPLETE_SURVEY"))
                .andExpect(jsonPath("$.details.missingQuestionIds", hasSize(1)))
                .andExpect(jsonPath("$.details.missingQuestionIds[0]").value("q1"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.entries", hasSize(0)));

        mockMvc.perform(submitSurvey(eventId, RESIDENT2, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["opt2"]}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newBalance").value(5));
    }

    @Test
    void invalidOptionIsRejectedAndDoesNotCreateParticipation() throws Exception {
        String eventId = createPublishedSurvey(
                "Опрос с неверным вариантом",
                5,
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                null
        );

        mockMvc.perform(submitSurvey(eventId, RESIDENT, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["unknown"]}]}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.invalidQuestionIds[0]").value("q1"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void submissionOutsideParticipationWindowIsRejected() throws Exception {
        String eventId = createPublishedSurvey(
                "Опрос ещё не начался",
                5,
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(7200),
                null
        );

        mockMvc.perform(submitSurvey(eventId, RESIDENT, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WINDOW_CLOSED"))
                .andExpect(jsonPath("$.message").value("Окно участия закрыто"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void surveyRejectsOtherVerificationTypes() throws Exception {
        String eventId = createPublishedEvent("""
                {
                  "title": "Субботник не опрос",
                  "description": "Описание",
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(
                iso(Instant.now().minusSeconds(120)),
                iso(Instant.now().plusSeconds(3600))
        ));

        mockMvc.perform(submitSurvey(eventId, RESIDENT, """
                        {"answers":[]}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Мероприятие не является опросом"));
    }

    @Test
    void organizerCannotSubmitSurvey() throws Exception {
        String eventId = createPublishedSurvey(
                "Опрос для проверки прав",
                5,
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                null
        );

        mockMvc.perform(submitSurvey(eventId, ORGANIZER, """
                        {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                        """))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submitSurvey(
            String eventId,
            String user,
            String body
    ) {
        return post("/api/v1/events/{id}/survey-submissions", eventId)
                .header("X-Demo-User", user)
                .contentType(APPLICATION_JSON)
                .content(body);
    }

    private String createPublishedSurvey(
            String title,
            int points,
            Instant startsAt,
            Instant endsAt,
            String imageUrl
    ) throws Exception {
        String imageField = imageUrl == null ? "" : "\"imageUrl\": \"" + imageUrl + "\",";
        String payload = """
                {
                  "title": "%s",
                  "description": "Ответьте на вопросы о приоритетах ремонта",
                  %s
                  "points": %d,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "SURVEY",
                  "surveyQuestions": [
                    {
                      "id": "q1",
                      "text": "Что нужно обновить в первую очередь?",
                      "type": "SINGLE_CHOICE",
                      "required": true,
                      "options": [
                        {"id": "opt1", "text": "Освещение"},
                        {"id": "opt2", "text": "Скамейки"}
                      ]
                    },
                    {
                      "id": "q2",
                      "text": "Что ещё важно?",
                      "type": "MULTI_CHOICE",
                      "required": false,
                      "options": [
                        {"id": "opt3", "text": "Дорожки"},
                        {"id": "opt4", "text": "Клумбы"}
                      ]
                    }
                  ]
                }
                """.formatted(title, imageField, points, iso(startsAt), iso(endsAt));
        return createPublishedEvent(payload);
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

    private static String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }
}
