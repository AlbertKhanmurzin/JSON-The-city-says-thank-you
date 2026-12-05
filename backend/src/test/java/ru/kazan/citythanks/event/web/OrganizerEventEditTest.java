package ru.kazan.citythanks.event.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.event.api.EventService;
import ru.kazan.citythanks.event.domain.EventVersionDraft;
import ru.kazan.citythanks.event.domain.VerificationType;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationDecisionService;
import ru.kazan.citythanks.moderation.api.ModerationInfo;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecisionDraft;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.participation.api.ParticipationApi;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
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
class OrganizerEventEditTest {

    private static final String ORGANIZER = "organizer";
    private static final AtomicInteger TITLE_SEQUENCE = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventService eventService;

    @Autowired
    private ModerationApi moderationApi;

    @Autowired
    private ModerationDecisionService decisionService;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @MockitoBean
    private ParticipationApi participationApi;

    @BeforeEach
    void setUpAgent() {
        when(moderationAgent.assess(any())).thenReturn(allowResponse());
    }

    @Test
    void createsNewVersionAndRestartsPipelineWithoutPublishing() throws Exception {
        String eventId = createEvent(qrPayload(uniqueTitle("Субботник edit"), "2026-12-20T07:00:00Z",
                "2026-12-20T11:00:00Z"));
        awaitStatus(eventId, "PENDING_MODERATION");

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник edit обновлён", "2026-12-20T07:00:00Z",
                                "2026-12-20T11:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andExpect(jsonPath("$.versionData.version").value(2))
                .andExpect(jsonPath("$.versionData.title").value("Субботник edit обновлён"))
                .andExpect(jsonPath("$.warnings", hasSize(0)))
                .andExpect(jsonPath("$.lockedFields", hasSize(0)));

        String detail = awaitStatus(eventId, "PENDING_MODERATION");
        assertThat((Integer) JsonPath.read(detail, "$.currentVersion")).isEqualTo(2);
        assertThat((String) JsonPath.read(detail, "$.verdict")).isEqualTo("ALLOW");
        assertThat((String) JsonPath.read(detail, "$.decisionSource")).isEqualTo("AGENT");
        assertThat((List<?>) JsonPath.read(detail, "$.versionHistory")).hasSize(2);

        ModerationInfo info = moderationApi.getInfo(eventId, 2);
        assertThat(info.status()).isEqualTo(ModerationStatus.PENDING_MODERATION);
        assertThat(info.agentNoIssues()).isTrue();
        assertThat(info.status()).isNotEqualTo(ModerationStatus.PUBLISHED);
    }

    @Test
    void allowsEditingPublishedAndReturnedForRevisionEvents() throws Exception {
        String eventId = createEvent(qrPayload(uniqueTitle("Субботник editable"), "2026-12-20T07:00:00Z",
                "2026-12-20T11:00:00Z"));
        awaitStatus(eventId, "PENDING_MODERATION");
        decide(eventId, """
                {"expectedVersion":1,"verdict":"ALLOW"}
                """);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Субботник editable published"),
                                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(jsonPath("$.status").value("CHECKING"));

        awaitStatus(eventId, "PENDING_MODERATION");
        decide(eventId, """
                {"expectedVersion":2,"verdict":"REVIEW","organizerComment":"Уточните описание"}
                """);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Субботник editable revision"),
                                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(3))
                .andExpect(jsonPath("$.status").value("CHECKING"));
    }

    @Test
    void rejectsEditingDeniedEvent() throws Exception {
        String eventId = createEvent(qrPayload(uniqueTitle("Отклонённое мероприятие"),
                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z"));
        awaitStatus(eventId, "PENDING_MODERATION");
        decide(eventId, """
                {"expectedVersion":1,"verdict":"DENY","reason":"Нарушение правил"}
                """);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Отклонённое мероприятие"),
                                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message", containsString("Отклонённое")))
                .andExpect(jsonPath("$.message", containsString("нельзя редактировать")));
    }

    @Test
    void rejectsLockedSecretWordWhenParticipationsExist() throws Exception {
        String eventId = createEvent(secretWordPayload(uniqueTitle("Викторина lock")));
        awaitStatus(eventId, "PENDING_MODERATION");
        when(participationApi.hasParticipations(eventId)).thenReturn(true);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(secretWordPayloadWithSecret(uniqueTitle("Викторина lock"), "НОВОЕ")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FIELD_LOCKED"))
                .andExpect(jsonPath("$.details.lockedFields", hasItem("secretWord")));

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(1));
    }

    @Test
    void rejectsEditingWhileChecking() throws Exception {
        when(moderationAgent.assess(any())).thenAnswer(invocation -> {
            Thread.sleep(700);
            return allowResponse();
        });

        String eventId = createEvent(qrPayload(uniqueTitle("Субботник checking"), "2026-12-20T07:00:00Z",
                "2026-12-20T11:00:00Z"));

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Субботник checking 2"), "2026-12-20T07:00:00Z",
                                "2026-12-20T11:00:00Z")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_CHECKING"));
    }

    @Test
    void rejectsEditingCompletedEvent() throws Exception {
        Instant now = Instant.now();
        EventVersionDraft completedDraft = new EventVersionDraft(
                uniqueTitle("Завершённое мероприятие"),
                "Прошедшее мероприятие",
                null,
                25,
                now.minus(2, ChronoUnit.HOURS),
                now.minus(1, ChronoUnit.HOURS),
                VerificationType.QR,
                null,
                10,
                null
        );
        String eventId = eventService.createEvent(completedDraft, ORGANIZER).event().id();

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Завершённое мероприятие"),
                                now.plus(1, ChronoUnit.HOURS).toString(),
                                now.plus(2, ChronoUnit.HOURS).toString())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message", containsString("Завершённое")));
    }

    @Test
    void cannotChangeStartDateAfterEventStarted() throws Exception {
        Instant now = Instant.now();
        Instant startsAt = now.minus(2, ChronoUnit.MINUTES);
        Instant endsAt = now.plus(2, ChronoUnit.HOURS);
        String eventId = createEvent(qrPayload(uniqueTitle("Начавшийся субботник"),
                startsAt.toString(), endsAt.toString()));
        awaitStatus(eventId, "PENDING_MODERATION");

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Начавшийся субботник"),
                                now.plus(1, ChronoUnit.HOURS).toString(), endsAt.toString())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message", containsString("дате начала")));
    }

    @Test
    void warnsWhenQrDatesChangeWithExistingRegistrations() throws Exception {
        String eventId = createEvent(qrPayload(uniqueTitle("Субботник registration"),
                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z"));
        awaitStatus(eventId, "PENDING_MODERATION");
        when(participationApi.hasRegistrations(eventId)).thenReturn(true);

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(uniqueTitle("Субботник registration"),
                                "2026-12-21T07:00:00Z", "2026-12-21T11:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(jsonPath("$.warnings", hasSize(1)))
                .andExpect(jsonPath("$.warnings[0]", containsString("записи сохранены")));
    }

    @Test
    void previousVersionDenyMarksAgentAllowAsPriority() throws Exception {
        String eventId = createEvent(qrPayload(uniqueTitle("Субботник priority"),
                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z"));
        awaitStatus(eventId, "PENDING_MODERATION");

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload("Субботник priority новая версия",
                                "2026-12-20T07:00:00Z", "2026-12-20T11:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(jsonPath("$.status").value("CHECKING"));
        awaitStatus(eventId, "PENDING_MODERATION");

        decisionService.append(new ModerationDecisionDraft(
                eventId,
                1,
                "DENY",
                DecisionSource.MODERATOR,
                "Отклонено модератором",
                "Нарушение правил",
                List.of(),
                null,
                List.of(),
                "Нарушение правил",
                null,
                Map.of(),
                "moderator"
        ));
        assertThat(moderationApi.getInfo(eventId, 1).status()).isEqualTo(ModerationStatus.DENIED);

        ModerationInfo info = moderationApi.getInfo(eventId, 2);
        assertThat(info.priority()).isTrue();
        assertThat(info.status()).isEqualTo(ModerationStatus.PENDING_MODERATION);
    }

    private void decide(String eventId, String body) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", "moderator")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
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

    private static AgentResponse allowResponse() {
        return new AgentResponse(
                "ALLOW",
                "Вопросов нет",
                "Нарушений не найдено",
                List.of(),
                null
        );
    }

    private static String uniqueTitle(String base) {
        return base + " #" + TITLE_SEQUENCE.incrementAndGet();
    }

    private static String qrPayload(String title, String startsAt, String endsAt) {
        return """
                {
                  "title": "%s",
                  "description": "Уборка территории",
                  "points": 25,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title, startsAt, endsAt);
    }

    private static String secretWordPayload(String title) {
        return secretWordPayloadWithSecret(title, "КАЗАНЬ");
    }

    private static String secretWordPayloadWithSecret(String title, String secretWord) {
        return """
                {
                  "title": "%s",
                  "description": "Произнесите слово на стенде",
                  "points": 10,
                  "startsAt": "2026-12-22T09:00:00Z",
                  "endsAt": "2026-12-22T18:00:00Z",
                  "verificationType": "SECRET_WORD",
                  "slots": 10,
                  "secretWord": "%s"
                }
                """.formatted(title, secretWord);
    }
}
