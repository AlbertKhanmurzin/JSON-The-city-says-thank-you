package ru.kazan.citythanks.participation.infra;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandler;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandlerRegistry;
import ru.kazan.citythanks.participation.domain.confirmation.QrHandler;
import ru.kazan.citythanks.participation.domain.confirmation.SecretWordHandler;
import ru.kazan.citythanks.participation.domain.confirmation.SurveyHandler;

import java.util.List;

@Configuration
public class ParticipationConfiguration {

    @Bean
    public ParticipationHandler surveyHandler() {
        return new SurveyHandler();
    }

    @Bean
    public ParticipationHandler qrHandler() {
        return new QrHandler();
    }

    @Bean
    public ParticipationHandler secretWordHandler() {
        return new SecretWordHandler();
    }

    @Bean
    public ParticipationHandlerRegistry participationHandlerRegistry(List<ParticipationHandler> handlers) {
        return new ParticipationHandlerRegistry(handlers);
    }
}
