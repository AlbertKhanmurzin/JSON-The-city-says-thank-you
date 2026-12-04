package ru.kazan.citythanks.moderation.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.kazan.citythanks.moderation.domain.DecisionSource;
import ru.kazan.citythanks.moderation.domain.ModerationDecision;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgentException;
import ru.kazan.citythanks.moderation.domain.agent.RiskFlag;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModerationPipelineIntegrationTest {

    private static final String ORGANIZER = "organizer";
    private static final AtomicInteger TITLE_SEQUENCE = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ModerationApi moderationApi;

    @Autowired
    private ModerationDecisionService decisionService;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @Test
    void scriptFailureBlocksImmediatelyWithoutCallingAgent() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(pastEventPayload()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"))
                .andExpect(jsonPath("$.verdict").value("DENY"))
                .andExpect(jsonPath("$.decisionSource").value("SCRIPT"))
                .andExpect(jsonPath("$.denyReason", containsString("Дата")))
                .andExpect(jsonPath("$.checkFailures", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.checkFailures[0].code").value("dates_not_in_past"))
                .andExpect(jsonPath("$.checkFailures[0].status").value("FAIL"))
                .andReturn();

        String eventId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        ModerationInfo info = moderationApi.getInfo(eventId, 1);
        assertThat(info.status()).isEqualTo(ModerationStatus.DENIED);
        assertThat(info.verdict()).isEqualTo("DENY");
        assertThat(info.decisionSource()).isEqualTo("SCRIPT");
        verifyNoInteractions(moderationAgent);
    }

    @Test
    void agentAllowSetsAgentNoIssuesAndWaitsForModerator() throws Exception {
        when(moderationAgent.assess(any())).thenReturn(new AgentResponse(
                "ALLOW",
                "Мероприятие не вызывает вопросов.",
                "Обязательные поля заполнены, нарушений нет.",
                List.of(),
                null
        ));

        String eventId = createEvent(uniqueTitle("Субботник ALLOW"));

        String body = awaitEventStatus(eventId, "PENDING_MODERATION");
        assertThat((String) JsonPath.read(body, "$.verdict")).isEqualTo("ALLOW");
        assertThat((String) JsonPath.read(body, "$.decisionSource")).isEqualTo("AGENT");
        assertThat((String) JsonPath.read(body, "$.status")).isNotEqualTo("PUBLISHED");

        ModerationInfo info = moderationApi.getInfo(eventId, 1);
        assertThat(info.status()).isEqualTo(ModerationStatus.PENDING_MODERATION);
        assertThat(info.agentNoIssues()).isTrue();
        assertThat(info.organizerComment()).isNull();

        verify(moderationAgent, org.mockito.Mockito.timeout(TimeUnit.SECONDS.toMillis(1))).assess(any());
    }

    @Test
    void agentReviewExposesOrganizerComment() throws Exception {
        when(moderationAgent.assess(any())).thenReturn(new AgentResponse(
                "REVIEW",
                "Мероприятие требует проверки.",
                "Описание недостаточно конкретное.",
                List.of(new RiskFlag("vague_conditions", "description", "Нет точки сбора")),
                "Уточните точку сбора участников."
        ));

        String eventId = createEvent(uniqueTitle("Субботник REVIEW"));

        String body = awaitEventStatus(eventId, "NEEDS_REVISION");
        assertThat((String) JsonPath.read(body, "$.verdict")).isEqualTo("REVIEW");
        assertThat((String) JsonPath.read(body, "$.decisionSource")).isEqualTo("AGENT");
        assertThat((String) JsonPath.read(body, "$.organizerComment"))
                .isEqualTo("Уточните точку сбора участников.");

        ModerationInfo info = moderationApi.getInfo(eventId, 1);
        assertThat(info.agentNoIssues()).isFalse();
    }

    @Test
    void agentFailureFallsBackToReviewWithLlmUnavailable() throws Exception {
        when(moderationAgent.assess(any()))
                .thenThrow(ModerationAgentException.unavailable("Сеть недоступна"));

        String eventId = createEvent(uniqueTitle("Субботник ERROR"));

        String body = awaitEventStatus(eventId, "NEEDS_REVISION");
        assertThat((String) JsonPath.read(body, "$.verdict")).isEqualTo("REVIEW");
        assertThat((String) JsonPath.read(body, "$.decisionSource")).isEqualTo("AGENT");
        assertThat((String) JsonPath.read(body, "$.organizerComment")).isNotBlank();

        ModerationDecision active = decisionService.activeDecision(eventId, 1).orElseThrow();
        assertThat(active.source()).isEqualTo(DecisionSource.AGENT);
        assertThat(active.riskFlags()).extracting(RiskFlag::code).containsExactly("llm_unavailable");
        assertThat(active.riskFlags()).extracting(RiskFlag::comment)
                .containsExactly("Мероприятие не проверено агентом");
        assertThat(active.reasoning()).contains("Сеть недоступна");
        assertThat(moderationApi.getInfo(eventId, 1).agentNoIssues()).isFalse();
    }

    @Test
    void agentTimeoutFallsBackToReviewWithTimeoutFlag() throws Exception {
        when(moderationAgent.assess(any()))
                .thenThrow(ModerationAgentException.timeout("Таймаут провайдера"));

        String eventId = createEvent(uniqueTitle("Субботник TIMEOUT"));

        awaitEventStatus(eventId, "NEEDS_REVISION");

        ModerationDecision active = decisionService.activeDecision(eventId, 1).orElseThrow();
        assertThat(active.source()).isEqualTo(DecisionSource.AGENT);
        assertThat(active.riskFlags()).extracting(RiskFlag::code).containsExactly("timeout");
        assertThat(active.riskFlags()).extracting(RiskFlag::comment)
                .containsExactly("Мероприятие не проверено агентом");
    }

    private String createEvent(String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", ORGANIZER)
                        .contentType(APPLICATION_JSON)
                        .content(qrPayload(title)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKING"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String awaitEventStatus(String eventId, String expectedStatus) throws Exception {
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

    private static String uniqueTitle(String base) {
        return base + " #" + TITLE_SEQUENCE.incrementAndGet();
    }

    private static String qrPayload(String title) {
        return """
                {
                  "title": "%s",
                  "description": "Уборка территории, перчатки и мешки выдаём на месте.",
                  "points": 25,
                  "startsAt": "2026-12-20T07:00:00Z",
                  "endsAt": "2026-12-20T11:00:00Z",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(title);
    }

    private static String pastEventPayload() {
        return """
                {
                  "title": "Просроченное мероприятие #%d",
                  "description": "Мероприятие с прошедшими датами.",
                  "points": 25,
                  "startsAt": "2026-01-01T07:00:00Z",
                  "endsAt": "2026-01-01T11:00:00Z",
                  "verificationType": "QR",
                  "slots": 10
                }
                """.formatted(TITLE_SEQUENCE.incrementAndGet());
    }
}
