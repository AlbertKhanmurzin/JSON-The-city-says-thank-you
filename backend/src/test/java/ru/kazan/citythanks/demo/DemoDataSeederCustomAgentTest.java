package ru.kazan.citythanks.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponse;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Демо-сид не должен зависеть от вердиктов реальной LLM: даже если агент разрешает все
 * заявки, каталог и примеры для очереди модератора должны быть готовы.
 */
@SpringBootTest(properties = "moderation.agent.provider=custom")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Import(DemoDataSeederCustomAgentTest.CustomAgentConfiguration.class)
class DemoDataSeederCustomAgentTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedsCatalogAndModerationSamplesWhenAgentAllowsEverything() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/events").header("X-Demo-User", "resident"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)));

        mockMvc.perform(get("/api/v1/moderation/events").header("X-Demo-User", "moderator"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.currentVersionData.title == 'Демо-заявка на проверку')].activeDecision.verdict")
                        .value("REVIEW"))
                .andExpect(jsonPath("$[?(@.currentVersionData.title == 'Демо-заявка, допущенная ИИ')].agentNoIssues")
                        .value(true))
                .andExpect(jsonPath("$[?(@.currentVersionData.title == 'Демо-нарушение правил')].activeDecision.verdict")
                        .value("DENY"));
    }

    @TestConfiguration
    static class CustomAgentConfiguration {

        @Bean
        ModerationAgent customModerationAgent() {
            return prompt -> new AgentResponse(
                    "ALLOW",
                    "Вопросов нет",
                    "Все обязательные проверки пройдены",
                    List.of(),
                    null
            );
        }
    }
}
