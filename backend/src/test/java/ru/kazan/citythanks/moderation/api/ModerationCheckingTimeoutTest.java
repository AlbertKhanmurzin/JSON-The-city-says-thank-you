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

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "moderation.checking-timeout=150ms")
@AutoConfigureMockMvc
class ModerationCheckingTimeoutTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ModerationDecisionService decisionService;

    @MockitoBean
    private ModerationAgent moderationAgent;

    @Test
    void timeoutMovesCheckingToReviewAndDiscardsLateAgentResult() throws Exception {
        when(moderationAgent.assess(any())).thenAnswer(invocation -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return new AgentResponse(
                    "ALLOW",
                    "Поздний ответ агента",
                    "Ответ пришёл после таймаута",
                    List.of(),
                    null
            );
        });

        MvcResult created = mockMvc.perform(post("/api/v1/organizer/events")
                        .header("X-Demo-User", "organizer")
                        .contentType(APPLICATION_JSON)
                        .content(payload()))
                .andExpect(status().isOk())
                .andReturn();
        String eventId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        String status = awaitStatus(eventId, "NEEDS_REVISION");
        assertThat(status).isEqualTo("NEEDS_REVISION");

        ModerationDecision timeoutDecision = decisionService.activeDecision(eventId, 1).orElseThrow();
        assertThat(timeoutDecision.source()).isEqualTo(DecisionSource.AGENT);
        assertThat(timeoutDecision.riskFlags()).extracting(flag -> flag.code()).containsExactly("timeout");

        Thread.sleep(700);

        ModerationDecision activeAfterLateResponse = decisionService.activeDecision(eventId, 1).orElseThrow();
        assertThat(activeAfterLateResponse.id()).isEqualTo(timeoutDecision.id());
        assertThat(decisionService.decisionsForVersion(eventId, 1)).hasSize(1);
    }

    private String awaitStatus(String eventId, String expectedStatus) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        String lastStatus = null;
        while (System.nanoTime() < deadline) {
            MvcResult result = mockMvc.perform(get("/api/v1/organizer/events/{id}", eventId)
                            .header("X-Demo-User", "organizer"))
                    .andExpect(status().isOk())
                    .andReturn();
            lastStatus = JsonPath.read(result.getResponse().getContentAsString(), "$.status");
            if (expectedStatus.equals(lastStatus)) {
                return lastStatus;
            }
            Thread.sleep(25);
        }
        fail("Не дождались статуса " + expectedStatus + ", последний статус: " + lastStatus);
        return lastStatus;
    }

    private static String payload() {
        return """
                {
                  "title": "Мероприятие с таймаутом проверки",
                  "description": "Описание мероприятия для проверки таймаута.",
                  "points": 25,
                  "startsAt": "2026-12-25T07:00:00Z",
                  "endsAt": "2026-12-25T11:00:00Z",
                  "verificationType": "QR",
                  "slots": 10
                }
                """;
    }
}
