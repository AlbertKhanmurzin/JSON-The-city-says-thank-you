package ru.kazan.citythanks.event.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.event.api.EventService;
import ru.kazan.citythanks.event.domain.EventVersionDraft;
import ru.kazan.citythanks.event.domain.VerificationType;

import java.time.Instant;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OrganizerEventApiTest {

    private static final String ORGANIZER = "organizer";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventService eventService;

    @Test
    void createsSurveyWithQuestionsAndImage() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(surveyPayload()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", startsWith("evt-")))
                .andExpect(jsonPath("$.currentVersion").value(1))
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andExpect(jsonPath("$.verdict").value(nullValue()))
                .andExpect(jsonPath("$.decisionSource").value(nullValue()))
                .andExpect(jsonPath("$.checkFailures", hasSize(0)))
                .andExpect(jsonPath("$.versionData.version").value(1))
                .andExpect(jsonPath("$.versionData.title").value("Опрос о благоустройстве сквера"))
                .andExpect(jsonPath("$.versionData.imageUrl")
                        .value("https://cdn.example.com/events/survey.jpg"))
                .andExpect(jsonPath("$.versionData.verificationType").value("SURVEY"))
                .andExpect(jsonPath("$.versionData.surveyQuestions", hasSize(1)))
                .andExpect(jsonPath("$.versionData.surveyQuestions[0].id").value("q1"))
                .andExpect(jsonPath("$.versionData.surveyQuestions[0].type").value("SINGLE_CHOICE"))
                .andExpect(jsonPath("$.versionData.surveyQuestions[0].required").value(true))
                .andExpect(jsonPath("$.versionData.surveyQuestions[0].options", hasSize(2)))
                .andExpect(jsonPath("$.versionData.surveyQuestions[0].options[1].text").value("Скамейки"))
                .andExpect(jsonPath("$.summary").doesNotExist())
                .andExpect(jsonPath("$.reasoning").doesNotExist())
                .andExpect(jsonPath("$.riskFlags").doesNotExist());
    }

    @Test
    void createsQrWithoutImage() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник у озера Кабан")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andExpect(jsonPath("$.versionData.verificationType").value("QR"))
                .andExpect(jsonPath("$.versionData.slots").value(10))
                .andExpect(jsonPath("$.versionData.imageUrl").value(nullValue()))
                .andExpect(jsonPath("$.versionData.surveyQuestions").value(nullValue()));
    }

    @Test
    void createsSecretWordEventAndReturnsSecretOnlyToOrganizerResponse() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(secretWordPayload()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionData.verificationType").value("SECRET_WORD"))
                .andExpect(jsonPath("$.versionData.secretWord").value("КАЗАНЬ"))
                .andExpect(jsonPath("$.versionData.slots").value(10))
                .andExpect(jsonPath("$.versionData.surveyQuestions").value(nullValue()));
    }

    @Test
    void rejectsSecretWordEventWithoutSlots() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Викторина без мест",
                                  "description": "Проверка обязательного количества мест",
                                  "points": 10,
                                  "startsAt": "2026-12-15T09:00:00Z",
                                  "endsAt": "2026-12-15T18:00:00Z",
                                  "verificationType": "SECRET_WORD",
                                  "secretWord": "КАЗАНЬ"
                                }
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("slots")));
    }

    @Test
    void listsOwnEventsAndReturnsDetailWithoutLlmFields() throws Exception {
        String eventId = createEvent(qrPayload());

        mockMvc.perform(get("/api/v1/organizer/events").header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(eventId)))
                .andExpect(jsonPath("$[0].summary").doesNotExist())
                .andExpect(jsonPath("$[0].reasoning").doesNotExist())
                .andExpect(jsonPath("$[0].riskFlags").doesNotExist());

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId))
                .andExpect(jsonPath("$.status").isString())
                .andExpect(jsonPath("$.versionData.title").value("Субботник в парке Горького"))
                .andExpect(jsonPath("$.versionHistory", hasSize(1)))
                .andExpect(jsonPath("$.versionHistory[0].version").value(1))
                .andExpect(jsonPath("$.versionHistory[0].createdBy").value(ORGANIZER))
                .andExpect(jsonPath("$.participants", hasSize(0)))
                .andExpect(jsonPath("$.registrations", hasSize(0)))
                .andExpect(jsonPath("$.summary").doesNotExist())
                .andExpect(jsonPath("$.reasoning").doesNotExist())
                .andExpect(jsonPath("$.riskFlags").doesNotExist())
                .andExpect(jsonPath("$.activeDecision").doesNotExist());
    }

    @Test
    void forbidsAccessToAnotherOrganizerEvent() throws Exception {
        EventVersionDraft foreignDraft = new EventVersionDraft(
                "Чужое мероприятие",
                "Описание",
                null,
                5,
                Instant.parse("2026-12-10T08:00:00Z"),
                Instant.parse("2026-12-10T12:00:00Z"),
                VerificationType.QR,
                null,
                5,
                null
        );
        String foreignEventId = eventService.createEvent(foreignDraft, "other-organizer").event().id();

        mockMvc.perform(get("/api/v1/organizer/events/{id}", foreignEventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void returnsNotFoundForUnknownEvent() throws Exception {
        mockMvc.perform(get("/api/v1/organizer/events/evt-unknown").header("X-Demo-User", ORGANIZER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void rejectsSurveyQuestionWithoutTypeAsValidationError() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Опрос без типа вопроса",
                                  "description": "Проверка валидации",
                                  "points": 5,
                                  "startsAt": "2026-12-10T08:00:00Z",
                                  "endsAt": "2026-12-20T20:00:00Z",
                                  "verificationType": "SURVEY",
                                  "surveyQuestions": [
                                    {
                                      "id": "q1",
                                      "text": "Вопрос без типа",
                                      "required": true,
                                      "options": [
                                        {"id": "opt1", "text": "Вариант"}
                                      ]
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("type")));
    }

    @Test
    void residentCannotCreateEvent() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", "resident")
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private String createEvent(String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private static String surveyPayload() {
        return """
                {
                  "title": "Опрос о благоустройстве сквера",
                  "description": "Ответьте на вопросы о приоритетах ремонта дорожек и освещения.",
                  "imageUrl": "https://cdn.example.com/events/survey.jpg",
                  "points": 5,
                  "startsAt": "2026-12-10T08:00:00Z",
                  "endsAt": "2026-12-20T20:00:00Z",
                  "verificationType": "SURVEY",
                  "secretWord": null,
                  "slots": null,
                  "surveyQuestions": [
                    {
                      "id": "q1",
                      "text": "Что нужно обновить в первую очередь?",
                      "type": "SINGLE_CHOICE",
                      "required": true,
                      "options": [
                        { "id": "opt1", "text": "Освещение" },
                        { "id": "opt2", "text": "Скамейки" }
                      ]
                    }
                  ]
                }
                """;
    }

    private static String qrPayload() {
        return qrPayload("Субботник в парке Горького");
    }

    private static String qrPayload(String title) {
        return """
                {
                  "title": "%s",
                  "description": "Уборка территории, перчатки и мешки выдаём на месте.",
                  "points": 25,
                  "startsAt": "2026-12-12T07:00:00Z",
                  "endsAt": "2026-12-12T11:00:00Z",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title);
    }

    private static String secretWordPayload() {
        return """
                {
                  "title": "Викторина о Казани",
                  "description": "Произнесите секретное слово на стенде мероприятия.",
                  "imageUrl": "https://cdn.example.com/events/quiz.jpg",
                  "points": 10,
                  "startsAt": "2026-12-15T09:00:00Z",
                  "endsAt": "2026-12-15T18:00:00Z",
                  "verificationType": "SECRET_WORD",
                  "slots": 10,
                  "secretWord": "КАЗАНЬ"
                }
                """;
    }
}
