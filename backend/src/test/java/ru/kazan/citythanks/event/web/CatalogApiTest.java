package ru.kazan.citythanks.event.web;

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
import static org.hamcrest.Matchers.hasItem;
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
class CatalogApiTest {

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
    void catalogShowsOnlyPublishedEventsWithImage() throws Exception {
        String publishedId = createPublishedEvent(surveyPayload(
                "Опубликованный опрос",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                "https://cdn.example.com/events/survey.jpg"
        ));
        String pendingId = createPendingEvent(surveyPayload(
                "Ещё не опубликованный опрос",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                "https://cdn.example.com/events/pending.jpg"
        ));

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(publishedId))
                .andExpect(jsonPath("$[0].imageUrl").value("https://cdn.example.com/events/survey.jpg"))
                .andExpect(jsonPath("$[0].secretWord").doesNotExist());

        mockMvc.perform(get("/api/v1/catalog/events/{id}", publishedId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/events/survey.jpg"))
                .andExpect(jsonPath("$.badge").value("ACTIVE"))
                .andExpect(jsonPath("$.verificationType").value("SURVEY"))
                .andExpect(jsonPath("$.surveyQuestions", hasSize(1)))
                .andExpect(jsonPath("$.surveyQuestions[0].options", hasSize(2)));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", pendingId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void hidesParticipatedEventFromResidentListButKeepsDetailAndOtherResidents() throws Exception {
        String eventId = createPublishedEvent(surveyPayload(
                "Опрос после участия",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600),
                "https://cdn.example.com/events/participated.jpg"
        ));

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(eventId));

        mockMvc.perform(post("/api/v1/events/{id}/survey-submissions", eventId)
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"answers":[{"questionId":"q1","selectedOptionIds":["opt1"]}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTO_ACCEPTED"));

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(eventId));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myParticipationStatus").value("AUTO_ACCEPTED"));

        mockMvc.perform(get("/api/v1/me/participations").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participations[*].eventId", hasItem(eventId)));
    }

    @Test
    void catalogSupportsQrAndSecretWordWithoutLeakingSecret() throws Exception {
        String secretWordId = createPublishedEvent(secretWordPayload(
                "Встреча со словом",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        ));
        String qrId = createPublishedEvent(qrPayload(
                "Субботник в парке",
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(7200)
        ));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", secretWordId)
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationType").value("SECRET_WORD"))
                .andExpect(jsonPath("$.secretWord").doesNotExist())
                .andExpect(jsonPath("$.surveyQuestions").doesNotExist())
                .andExpect(jsonPath("$.slotsTotal").value(10))
                .andExpect(jsonPath("$.slotsAvailable").value(10))
                .andExpect(jsonPath("$.registrationWindowOpen").value(true))
                .andExpect(jsonPath("$.registrationOpen").value(true))
                .andExpect(jsonPath("$.badge").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", qrId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationType").value("QR"))
                .andExpect(jsonPath("$.badge").value("UPCOMING"))
                .andExpect(jsonPath("$.registrationWindowOpen").value(true))
                .andExpect(jsonPath("$.slotsTotal").value(10))
                .andExpect(jsonPath("$.slotsAvailable").value(10))
                .andExpect(jsonPath("$.registrationOpen").value(true))
                .andExpect(jsonPath("$.walkInOpen").value(false));

        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.id == '%s')].registrationOpen".formatted(qrId)).value(true))
                .andExpect(jsonPath("$[?(@.id == '%s')].registrationOpen".formatted(secretWordId)).value(true));
    }

    private String createPendingEvent(String payload) throws Exception {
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

    private String createPublishedEvent(String payload) throws Exception {
        String eventId = createPendingEvent(payload);
        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", MODERATOR)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"expectedVersion":1,"verdict":"ALLOW"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"));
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

    private static String surveyPayload(
            String title,
            Instant startsAt,
            Instant endsAt,
            String imageUrl
    ) {
        return """
                {
                  "title": "%s",
                  "description": "Описание опроса",
                  "imageUrl": "%s",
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
                """.formatted(title, imageUrl, iso(startsAt), iso(endsAt));
    }

    private static String qrPayload(String title, Instant startsAt, Instant endsAt) {
        return """
                {
                  "title": "%s",
                  "description": "Описание субботника",
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title, iso(startsAt), iso(endsAt));
    }

    private static String secretWordPayload(String title, Instant startsAt, Instant endsAt) {
        return """
                {
                  "title": "%s",
                  "description": "Слово объявят на месте",
                  "points": 5,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "SECRET_WORD",
                  "slots": 10,
                  "secretWord": "КАЗАНЬ"
                }
                """.formatted(title, iso(startsAt), iso(endsAt));
    }

    private static String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }
}
