package ru.kazan.citythanks.moderation.infra;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.kazan.citythanks.moderation.domain.agent.AgentResponseValidator;
import ru.kazan.citythanks.moderation.domain.agent.ModerationPromptBuilder;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class ModerationExecutionConfiguration {

    @Bean(name = "moderationPipelineExecutor", destroyMethod = "shutdown")
    public ExecutorService moderationPipelineExecutor() {
        return Executors.newFixedThreadPool(4, namedThreadFactory("moderation-pipeline"));
    }

    @Bean(name = "moderationTimeoutScheduler", destroyMethod = "shutdown")
    public ScheduledExecutorService moderationTimeoutScheduler() {
        return Executors.newSingleThreadScheduledExecutor(namedThreadFactory("moderation-timeout"));
    }

    @Bean
    public ModerationPromptBuilder moderationPromptBuilder(VerdictRegistry verdictRegistry) {
        return new ModerationPromptBuilder(verdictRegistry);
    }

    @Bean
    public AgentResponseValidator agentResponseValidator(VerdictRegistry verdictRegistry) {
        return new AgentResponseValidator(verdictRegistry);
    }

    private static ThreadFactory namedThreadFactory(String prefix) {
        AtomicInteger sequence = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + "-" + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
