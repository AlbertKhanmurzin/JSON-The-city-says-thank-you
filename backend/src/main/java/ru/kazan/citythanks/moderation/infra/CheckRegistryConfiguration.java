package ru.kazan.citythanks.moderation.infra;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.kazan.citythanks.moderation.domain.CheckRegistry;
import ru.kazan.citythanks.moderation.domain.check.DatesNotInPastCheck;
import ru.kazan.citythanks.moderation.domain.check.EventsPerDayLimitCheck;
import ru.kazan.citythanks.moderation.domain.check.NoDuplicateCheck;
import ru.kazan.citythanks.moderation.domain.check.PointsWithinLimitCheck;
import ru.kazan.citythanks.moderation.domain.check.RequiredFieldsCheck;

import java.util.List;

@Configuration
public class CheckRegistryConfiguration {

    @Bean
    public CheckRegistry checkRegistry() {
        return new CheckRegistry(List.of(
                new RequiredFieldsCheck(),
                new DatesNotInPastCheck(),
                new NoDuplicateCheck(),
                new PointsWithinLimitCheck(),
                new EventsPerDayLimitCheck()
        ));
    }
}
