package ru.kazan.citythanks.moderation.domain.agent;

import java.util.Set;

public final class RiskFlagFields {

    public static final Set<String> ALLOWED = Set.of(
            "title",
            "description",
            "imageUrl",
            "points",
            "startsAt",
            "endsAt",
            "verificationType",
            "surveyQuestions",
            "slots",
            "secretWord"
    );

    private RiskFlagFields() {
    }
}
