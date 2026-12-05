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
import ru.kazan.citythanks.moderation.domain.agent.ModerationPrompt;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ModerationCabinetApiTest {

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @BeforeEach
    void setUpAgent() {
        when(moderationAgent.assess(any())).thenAnswer(invocation -> {
            ModerationPrompt prompt = invocation.getArgument(0);
            String userPrompt = prompt.userPrompt();
            if (userPrompt.contains("REVIEW-ME")) {
                return new AgentResponse(
                        "REVIEW",
                        "Мероприятие требует проверки.",
                        "Описание содержит неопределённость.",
                        List.of(new RiskFlag("vague_conditions", "description", "Нет точки сбора")),
                        "Уточните точку сбора участников."
                );
            }
            if (userPrompt.contains("DENY-ME")) {
                return new AgentResponse(
                        "DENY",
                        "Мероприятие нарушает правила.",
                        "Описание не соответствует правилам.",
                        List.of(new RiskFlag("policy_violation", "description", "Недопустимые условия")),
                        "Мероприятие отклонено."
                );
            }
            return new AgentResponse(
                    "ALLOW",
                    "Мероприятие не вызывает вопросов.",
                    "Нарушений не найдено.",
                    List.of(),
                    null
            );
        });
    }

    @Test
    void sortsQueueByStartsAtAndSupportsFilters() throws Exception {
        String later = createEventAndAwait(
                qrPayload("Позднее ALLOW-ME", "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null),
                "PENDING_MODERATION");
        String earlier = createEventAndAwait(
                qrPayload("Раннее ALLOW-ME", "2026-12-18T09:00:00Z", "2026-12-18T11:00:00Z", null),
                "PENDING_MODERATION");
        String review = createEventAndAwait(
                surveyPayload("Опрос REVIEW-ME", "https://cdn.example.com/events/review.jpg"),
                "NEEDS_REVISION");

        MvcResult list = mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(earlier)))
                .andExpect(jsonPath("$[*].id", hasItem(later)))
                .andExpect(jsonPath("$[?(@.id == '" + earlier + "')].bucket", hasItem("NEW")))
                .andExpect(jsonPath("$[?(@.id == '" + later + "')].bucket", hasItem("NEW")))
                .andReturn();
        List<String> ids = JsonPath.read(list.getResponse().getContentAsString(), "$[*].id");
        assertThat(ids.indexOf(earlier)).isLessThan(ids.indexOf(later));

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("group", "PRIORITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(review)))
                .andExpect(jsonPath("$[*].group", hasItem("PRIORITY")))
                .andExpect(jsonPath("$[?(@.id == '" + review + "')].bucket", hasItem("NEW")));

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("verdict", "ALLOW")
                        .param("source", "AGENT")
                        .param("verificationType", "QR")
                        .param("organizerId", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(earlier)))
                .andExpect(jsonPath("$[*].id", hasItem(later)))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.not(hasItem(review))));
    }

    @Test
    void hidesFinishedByDefaultAndReturnsThemInFinishedBucket() throws Exception {
        String finished = createEventImmediatelyDenied("Прошедшее DENY-ME");
        String upcoming = createEventAndAwait(
                qrPayload("Будущее REVIEW-ME", "2026-12-25T09:00:00Z", "2026-12-25T11:00:00Z", null),
                "NEEDS_REVISION");

        mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(upcoming)))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.not(hasItem(finished))));

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("includeFinished", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(finished)))
                .andExpect(jsonPath("$[?(@.id == '" + finished + "')].bucket", hasItem("FINISHED")))
                .andExpect(jsonPath("$[?(@.id == '" + finished + "')].group", hasItem("SUPERVISION")));
    }

    @Test
    void separatesNewProcessedAndAutoDeniedBucketsAndKeepsProcessedAccessible() throws Exception {
        String pending = createEventAndAwait(
                qrPayload("Новая ALLOW-ME", "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null),
                "PENDING_MODERATION");
        String processed = createEventAndAwait(
                qrPayload("Опубликованная ALLOW-ME", "2026-12-21T09:00:00Z", "2026-12-21T11:00:00Z", null),
                "PENDING_MODERATION");
        decide(processed, """
                {"expectedVersion":1,"verdict":"ALLOW"}
                """);
        String autoDenied = createEventAndAwait(
                qrPayload("Автоматически DENY-ME", "2026-12-23T09:00:00Z", "2026-12-23T11:00:00Z", null),
                "DENIED");

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("includeFinished", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + pending + "')].bucket", hasItem("NEW")))
                .andExpect(jsonPath("$[?(@.id == '" + processed + "')].bucket", hasItem("PROCESSED")))
                .andExpect(jsonPath("$[?(@.id == '" + autoDenied + "')].bucket", hasItem("PROCESSED")));

        mockMvc.perform(get("/api/v1/moderation/events/{id}", processed).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bucket").value("PROCESSED"))
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"))
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"));

        decide(processed, """
                {"expectedVersion":1,"verdict":"DENY","reason":"Отзыв после жалобы"}
                """);

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("includeFinished", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + processed + "')].bucket", hasItem("PROCESSED")))
                .andExpect(jsonPath("$[?(@.id == '" + processed + "')].activeDecision.verdict",
                        hasItem("DENY")));
    }

    @Test
    void includesCheckingEventsInNewBucketWithoutDecisionFormData() throws Exception {
        doAnswer(invocation -> {
            Thread.sleep(1000);
            return new AgentResponse(
                    "ALLOW",
                    "Мероприятие не вызывает вопросов.",
                    "Нарушений не найдено.",
                    List.of(),
                    null
            );
        }).when(moderationAgent).assess(any());

        String checking = createEvent(
                qrPayload("Проверяется CHECKING-ME", "2026-12-24T09:00:00Z", "2026-12-24T11:00:00Z", null));

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("includeFinished", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + checking + "')].bucket", hasItem("NEW")));

        mockMvc.perform(get("/api/v1/moderation/events/{id}", checking).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bucket").value("NEW"))
                .andExpect(jsonPath("$.activeDecision").doesNotExist());
    }

    @Test
    void moderatorSeesInternalLlmFieldsAndResidentDoesNotHaveAccess() throws Exception {
        String eventId = createEventAndAwait(
                surveyPayload("Опрос REVIEW-ME с картинкой", "https://cdn.example.com/events/review.jpg"),
                "NEEDS_REVISION");

        mockMvc.perform(get("/api/v1/moderation/events/{id}", eventId).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.summary").value("Мероприятие требует проверки."))
                .andExpect(jsonPath("$.activeDecision.reasoning").value("Описание содержит неопределённость."))
                .andExpect(jsonPath("$.activeDecision.riskFlags[0].code").value("vague_conditions"))
                .andExpect(jsonPath("$.activeDecision.organizerComment").value("Уточните точку сбора участников."))
                .andExpect(jsonPath("$.currentVersionData.imageUrl")
                        .value("https://cdn.example.com/events/review.jpg"))
                .andExpect(jsonPath("$.currentVersionData.surveyQuestions", hasSize(1)))
                .andExpect(jsonPath("$.group").value("PRIORITY"))
                .andExpect(jsonPath("$.bucket").value("NEW"))
                .andExpect(jsonPath("$.agentNoIssues").value(false));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").doesNotExist())
                .andExpect(jsonPath("$.reasoning").doesNotExist())
                .andExpect(jsonPath("$.riskFlags").doesNotExist());

        mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", "resident"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void agentNoIssuesIsVisibleForAgentAllowAndGroupIsSupervision() throws Exception {
        String eventId = createEventAndAwait(
                qrPayload("Обычное ALLOW-ME", "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null),
                "PENDING_MODERATION");

        mockMvc.perform(get("/api/v1/moderation/events/{id}", eventId).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentNoIssues").value(true))
                .andExpect(jsonPath("$.group").value("SUPERVISION"))
                .andExpect(jsonPath("$.bucket").value("NEW"))
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"))
                .andExpect(jsonPath("$.activeDecision.source").value("AGENT"));
    }

    @Test
    void marksCardSeenAndDiffShowsChangesBetweenVersions() throws Exception {
        String eventId = createEventAndAwait(
                qrPayload("Субботник DETAIL-ME", "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null),
                "PENDING_MODERATION");

        mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + eventId + "')].isNew", hasItem(true)));

        mockMvc.perform(get("/api/v1/moderation/events/{id}", eventId).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderatorSeenVersion").value(1))
                .andExpect(jsonPath("$.isNew").value(false))
                .andExpect(jsonPath("$.isChanged").value(false));

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник DETAIL-ME обновлён",
                                "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2));
        awaitStatus(eventId, "PENDING_MODERATION");

        mockMvc.perform(get("/api/v1/moderation/events")
                        .header("X-Demo-User", MODERATOR)
                        .param("changedOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + eventId + "')].isChanged", hasItem(true)));

        mockMvc.perform(get("/api/v1/moderation/events/{id}/diff", eventId).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromVersion").value(1))
                .andExpect(jsonPath("$.toVersion").value(2))
                .andExpect(jsonPath("$.changes[?(@.field == 'title')].newValue",
                        hasItem("Субботник DETAIL-ME обновлён")));

        mockMvc.perform(get("/api/v1/moderation/events/{id}", eventId).header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isChanged").value(false))
                .andExpect(jsonPath("$.versionHistory", hasSize(2)));
    }

    @Test
    void auditLogsAreAvailableForModeratorWithPagination() throws Exception {
        createEventAndAwait(
                qrPayload("Субботник AUDIT-ME", "2026-12-20T09:00:00Z", "2026-12-20T11:00:00Z", null),
                "PENDING_MODERATION");

        mockMvc.perform(get("/api/v1/moderation/audit-logs")
                        .header("X-Demo-User", MODERATOR)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", org.hamcrest.Matchers.greaterThan(2)))
                .andExpect(jsonPath("$.items[0].actor").isString())
                .andExpect(jsonPath("$.items[0].action").isString())
                .andExpect(jsonPath("$.items[0].entity").value("Event"));

        mockMvc.perform(get("/api/v1/moderation/audit-logs").header("X-Demo-User", "resident"))
                .andExpect(status().isForbidden());
    }

    private String createEventAndAwait(String payload, String expectedStatus) throws Exception {
        String eventId = createEvent(payload);
        awaitStatus(eventId, expectedStatus);
        return eventId;
    }

    private void decide(String eventId, String body) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", MODERATOR)
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private String createEventImmediatelyDenied(String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(title, "2026-01-01T09:00:00Z", "2026-01-01T11:00:00Z", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createEvent(String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String awaitStatus(String eventId, String expectedStatus) throws Exception {
        String lastBody = null;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            MvcResult result = mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId)
                            .header("X-Demo-User", ORGANIZER))
                    .andExpect(status().isOk())
                    .andReturn();
            lastBody = result.getResponse().getContentAsString();
            String actualStatus = JsonPath.read(lastBody, "$.status");
            if (expectedStatus.equals(actualStatus)) {
                return lastBody;
            }
            Thread.sleep(20);
        }
        fail("Не дождались статуса " + expectedStatus + ", последний ответ: " + lastBody);
        return lastBody;
    }

    private static String qrPayload(String title, String startsAt, String endsAt, String imageUrl) {
        String imageUrlField = imageUrl == null ? "" : "\"imageUrl\": \"" + imageUrl + "\",";
        return """
                {
                  "title": "%s",
                  "description": "Описание мероприятия",
                  %s
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title, imageUrlField, startsAt, endsAt);
    }

    private static String surveyPayload(String title, String imageUrl) {
        return """
                {
                  "title": "%s",
                  "description": "Опрос о благоустройстве",
                  "imageUrl": "%s",
                  "points": 5,
                  "startsAt": "2026-12-22T09:00:00Z",
                  "endsAt": "2026-12-22T18:00:00Z",
                  "verificationType": "SURVEY",
                  "surveyQuestions": [
                    {
                      "id": "q1",
                      "text": "Что обновить?",
                      "type": "SINGLE_CHOICE",
                      "required": true,
                      "options": [
                        { "id": "opt1", "text": "Освещение" },
                        { "id": "opt2", "text": "Скамейки" }
                      ]
                    }
                  ]
                }
                """.formatted(title, imageUrl);
    }
}
