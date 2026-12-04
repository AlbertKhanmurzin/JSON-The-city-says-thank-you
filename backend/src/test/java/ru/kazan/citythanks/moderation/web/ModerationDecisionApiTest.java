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

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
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
class ModerationDecisionApiTest {

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";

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
    void allowByModeratorPublishesEventAndWritesAudit() throws Exception {
        String eventId = createPendingEvent("Субботник ALLOW decision");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(1))
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"))
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.verdict").value("ALLOW"))
                .andExpect(jsonPath("$.decisionSource").value("MODERATOR"));

        mockMvc.perform(get("/api/v1/moderation/audit-logs").header("X-Demo-User", MODERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("MODERATION_DECISION"))
                .andExpect(jsonPath("$.items[0].actor").value(MODERATOR))
                .andExpect(jsonPath("$.items[0].entityId").value(eventId));
    }

    @Test
    void denyByModeratorDoesNotPublishAndExposesReason() throws Exception {
        String eventId = createPendingEvent("Субботник DENY decision");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Нарушение правил"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("DENY"))
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"))
                .andExpect(jsonPath("$.activeDecision.reason").value("Нарушение правил"));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"))
                .andExpect(jsonPath("$.decisionSource").value("MODERATOR"))
                .andExpect(jsonPath("$.denyReason").value("Нарушение правил"))
                .andExpect(jsonPath("$.status", org.hamcrest.Matchers.not("PUBLISHED")));
    }

    @Test
    void reviewByModeratorReturnsEventToOrganizer() throws Exception {
        String eventId = createPendingEvent("Субботник REVIEW decision");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"REVIEW","organizerComment":"Уточните описание"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("REVIEW"))
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"))
                .andExpect(jsonPath("$.activeDecision.organizerComment").value("Уточните описание"));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_REVISION"))
                .andExpect(jsonPath("$.organizerComment").value("Уточните описание"))
                .andExpect(jsonPath("$.decisionSource").value("MODERATOR"));
    }

    @Test
    void rejectsDecisionForStaleVersion() throws Exception {
        String eventId = createPendingEvent("Субботник stale decision");
        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник stale decision обновлён")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2));
        awaitStatus(eventId, "PENDING_MODERATION");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_MISMATCH"))
                .andExpect(jsonPath("$.message").value("Мероприятие изменено, обновите карточку"));
    }

    @Test
    void validatesRequiredReasonCommentAndVerdict() throws Exception {
        String eventId = createPendingEvent("Субботник validation decision");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY"}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("reason")));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"REVIEW"}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("organizerComment")));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"UNKNOWN"}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_MODERATION"));
    }

    @Test
    void repeatedDecisionIsAppendedToHistoryInsteadOfOverwriting() throws Exception {
        String eventId = createPendingEvent("Субботник repeated decision");

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"ALLOW"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("ALLOW"));

        mockMvc.perform(decide(eventId, """
                        {"expectedVersion":1,"verdict":"DENY","reason":"Отзыв после публикации"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.verdict").value("DENY"))
                .andExpect(jsonPath("$.decisionHistory[?(@.source == 'MODERATOR')]", hasSize(2)));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"))
                .andExpect(jsonPath("$.denyReason").value("Отзыв после публикации"));
    }

    @Test
    void residentCannotDecide() throws Exception {
        String eventId = createPendingEvent("Субботник resident decision");

        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", "resident")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"expectedVersion":1,"verdict":"ALLOW"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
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

    private String createPendingEvent(String title) throws Exception {
        String eventId = createEvent(qrPayload(title));
        awaitStatus(eventId, "PENDING_MODERATION");
        return eventId;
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

    private static String qrPayload(String title) {
        return """
                {
                  "title": "%s",
                  "description": "Описание мероприятия",
                  "points": 25,
                  "startsAt": "2026-12-20T09:00:00Z",
                  "endsAt": "2026-12-20T11:00:00Z",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title);
    }
}
