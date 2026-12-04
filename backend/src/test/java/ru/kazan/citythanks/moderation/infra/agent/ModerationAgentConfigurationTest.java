package ru.kazan.citythanks.moderation.infra.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;
import ru.kazan.citythanks.moderation.domain.agent.ModerationAgent;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class ModerationAgentConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ModerationAgentConfiguration.class)
            .withBean(RestClient.Builder.class, RestClient::builder)
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withBean(Clock.class, Clock::systemUTC);

    @Test
    void mockIsDefaultProvider() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ModerationAgent.class)).isInstanceOf(MockAgent.class);
        });
    }

    @Test
    void selectsOllamaProvider() {
        contextRunner
                .withPropertyValues("moderation.agent.provider=ollama")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(ModerationAgent.class)).isInstanceOf(OllamaAgent.class);
                });
    }

    @Test
    void selectsGigaChatProvider() {
        contextRunner
                .withPropertyValues("moderation.agent.provider=gigachat")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(ModerationAgent.class)).isInstanceOf(GigaChatAgent.class);
                });
    }
}
