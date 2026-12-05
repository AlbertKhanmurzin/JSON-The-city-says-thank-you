package ru.kazan.citythanks.participation.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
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
class SecretWordParticipationApiTest {

    private static final String ORGANIZER = "organizer";
    private static final String MODERATOR = "moderator";
    private static final String RESIDENT = "resident";
    private static final String RESIDENT2 = "resident2";
    private static final String SECRET = "КАЗАНЬ";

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
    void correctSecretWordCreatesParticipationAndAccruesPoints() throws Exception {
        String eventId = createPublishedSecretWord(
                "Встреча с секретом",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        );

        mockMvc.perform(submitSecretWord(eventId, RESIDENT, "  казанЬ  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participationId").isString())
                .andExpect(jsonPath("$.status").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.pointsAccrued").value(5))
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationType").value("SECRET_WORD"))
                .andExpect(jsonPath("$.myParticipationStatus").value("AUTO_ACCEPTED"))
                .andExpect(jsonPath("$.secretWord").doesNotExist());

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(5))
                .andExpect(jsonPath("$.entries", hasSize(1)));

        mockMvc.perform(submitSecretWord(eventId, RESIDENT, SECRET))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PARTICIPATED"));
    }

    @Test
    void wrongSecretWordIsRejectedAndCanBeRetried() throws Exception {
        String eventId = createPublishedSecretWord(
                "Встреча с секретом для ошибки",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        );

        mockMvc.perform(submitSecretWord(eventId, RESIDENT2, "НЕВЕРНО"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SECRET_WORD"))
                .andExpect(jsonPath("$.message").value("Неверное секретное слово"));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(submitSecretWord(eventId, RESIDENT2, SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newBalance").value(5));
    }

    @Test
    void submissionOutsideWindowIsRejected() throws Exception {
        String eventId = createPublishedSecretWord(
                "Встреча ещё не началась",
                Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(7200)
        );

        mockMvc.perform(submitSecretWord(eventId, RESIDENT, SECRET))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("WINDOW_CLOSED"));
    }

    @Test
    void secretWordSubmissionRejectsOtherVerificationTypes() throws Exception {
        String eventId = createPublishedQr(
                "Субботник не секретное слово",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        );

        mockMvc.perform(submitSecretWord(eventId, RESIDENT, SECRET))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Мероприятие не является подтверждением секретного слова"));
    }

    @Test
    void secretWordIsNotLeakedToAgentPromptOrResident() throws Exception {
        String eventId = createPendingSecretWord(
                "Встреча без утечек",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        );

        ArgumentCaptor<ModerationPrompt> promptCaptor = ArgumentCaptor.forClass(ModerationPrompt.class);
        verify(moderationAgent, org.mockito.Mockito.timeout(TimeUnit.SECONDS.toMillis(2)))
                .assess(promptCaptor.capture());
        assertThat(promptCaptor.getValue().userPrompt()).doesNotContain(SECRET);
        assertThat(promptCaptor.getValue().systemPrompt()).doesNotContain(SECRET);

        publish(eventId);

        mockMvc.perform(get("/api/v1/catalog/events/{id}", eventId).header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secretWord").doesNotExist());

        mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId).header("X-Demo-User", ORGANIZER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionData.secretWord").value(SECRET));
    }

    @Test
    void secretWordCannotBeDuplicatedInPublicFields() throws Exception {
        mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Встреча с секретом",
                                  "description": "Приходите в КАЗАНЬ",
                                  "points": 5,
                                  "startsAt": "%s",
                                  "endsAt": "%s",
                                  "verificationType": "SECRET_WORD",
                                  "slots": 10,
                                  "secretWord": "КАЗАНЬ"
                                }
                                """.formatted(
                                iso(Instant.now().minusSeconds(120)),
                                iso(Instant.now().plusSeconds(3600))
                        )))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("secretWord")));
    }

    @Test
    void secretWordChangeIsLockedAfterFirstParticipation() throws Exception {
        Instant startsAt = Instant.now().minusSeconds(120);
        Instant endsAt = Instant.now().plusSeconds(3600);
        String eventId = createPublishedSecretWord("Встреча с блокировкой", startsAt, endsAt);

        mockMvc.perform(submitSecretWord(eventId, RESIDENT, SECRET))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/organizer/events/{id}", eventId)
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(secretWordPayload("Встреча с блокировкой", startsAt, endsAt, "НОВОЕ")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FIELD_LOCKED"))
                .andExpect(jsonPath("$.details.lockedFields", hasItem("secretWord")));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submitSecretWord(
            String eventId,
            String user,
            String secretWord
    ) {
        return post("/api/v1/events/{id}/secret-word-submissions", eventId)
                .header("X-Demo-User", user)
                .contentType(APPLICATION_JSON)
                .content("""
                        {"secretWord":"%s"}
                        """.formatted(secretWord));
    }

    private String createPublishedSecretWord(String title, Instant startsAt, Instant endsAt) throws Exception {
        String eventId = createPendingSecretWord(title, startsAt, endsAt);
        publish(eventId);
        return eventId;
    }

    private String createPendingSecretWord(String title, Instant startsAt, Instant endsAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(secretWordPayload(title, startsAt, endsAt, SECRET)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        String eventId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        awaitStatus(eventId, "PENDING_MODERATION");
        return eventId;
    }

    private String createPublishedQr(String title, Instant startsAt, Instant endsAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "description": "Уборка территории",
                                  "points": 25,
                                  "startsAt": "%s",
                                  "endsAt": "%s",
                                  "verificationType": "QR",
                                  "slots": 10
                                }
                                """.formatted(title, iso(startsAt), iso(endsAt))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        String eventId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        awaitStatus(eventId, "PENDING_MODERATION");
        publish(eventId);
        return eventId;
    }

    private void publish(String eventId) throws Exception {
        mockMvc.perform(post("/api/v1/moderation/events/{id}/decisions", eventId)
                        .header("X-Demo-User", MODERATOR)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"expectedVersion":1,"verdict":"ALLOW"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDecision.source").value("MODERATOR"));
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

    private static String secretWordPayload(
            String title,
            Instant startsAt,
            Instant endsAt,
            String secretWord
    ) {
        return """
                {
                  "title": "%s",
                  "description": "Слово объявят на месте",
                  "points": 5,
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "verificationType": "SECRET_WORD",
                  "slots": 10,
                  "secretWord": "%s"
                }
                """.formatted(title, iso(startsAt), iso(endsAt), secretWord);
    }

    private static String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }
}
