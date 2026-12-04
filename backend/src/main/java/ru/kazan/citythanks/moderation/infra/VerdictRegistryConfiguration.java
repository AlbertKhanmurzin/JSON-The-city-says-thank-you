package ru.kazan.citythanks.moderation.infra;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictDefinition;
import ru.kazan.citythanks.moderation.domain.verdict.VerdictRegistry;

import java.util.List;

@Configuration
public class VerdictRegistryConfiguration {

    public static final String ALLOW = "ALLOW";
    public static final String DENY = "DENY";
    public static final String REVIEW = "REVIEW";

    @Bean
    public VerdictRegistry verdictRegistry() {
        return new VerdictRegistry(List.of(
                new VerdictDefinition(
                        ALLOW,
                        "Мероприятие соответствует правилам и может быть разрешено.",
                        true,
                        false,
                        false,
                        true
                ),
                new VerdictDefinition(
                        DENY,
                        "Мероприятие нарушает правила и должно быть запрещено.",
                        false,
                        false,
                        true,
                        true
                ),
                new VerdictDefinition(
                        REVIEW,
                        "Мероприятие требует ручной проверки модератором.",
                        false,
                        true,
                        true,
                        true
                )
        ));
    }
}
