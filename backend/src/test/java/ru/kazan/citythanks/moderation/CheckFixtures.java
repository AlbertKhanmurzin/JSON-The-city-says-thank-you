package ru.kazan.citythanks.moderation;

import ru.kazan.citythanks.moderation.domain.CheckContext;
import ru.kazan.citythanks.moderation.domain.CheckMode;
import ru.kazan.citythanks.moderation.domain.CheckSurveyOption;
import ru.kazan.citythanks.moderation.domain.CheckSurveyQuestion;
import ru.kazan.citythanks.moderation.domain.CheckVersion;
import ru.kazan.citythanks.moderation.domain.QuestionKind;
import ru.kazan.citythanks.moderation.domain.VerificationKind;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public final class CheckFixtures {

    public static final Instant NOW = Instant.parse("2026-05-10T12:00:00Z");
    public static final Instant STARTS_AT = NOW.plus(Duration.ofDays(1));
    public static final Instant ENDS_AT = NOW.plus(Duration.ofDays(2));

    private CheckFixtures() {
    }

    public static CheckContext createContext(CheckVersion version) {
        return createContext(version, List.of(), 0);
    }

    public static CheckContext createContext(
            CheckVersion version,
            List<CheckVersion> organizerCurrentVersions,
            int eventsCreatedInLast24Hours
    ) {
        return new CheckContext(
                CheckMode.CREATE,
                NOW,
                version,
                null,
                organizerCurrentVersions,
                eventsCreatedInLast24Hours,
                100,
                10
        );
    }

    public static CheckContext editContext(CheckVersion version, CheckVersion previousVersion) {
        return new CheckContext(
                CheckMode.EDIT,
                NOW,
                version,
                previousVersion,
                List.of(previousVersion),
                0,
                100,
                10
        );
    }

    public static CheckVersion survey() {
        return survey("Опрос о благоустройстве сквера", STARTS_AT, ENDS_AT);
    }

    public static CheckVersion survey(String title, Instant startsAt, Instant endsAt) {
        return new CheckVersion(
                "evt-1",
                1,
                title,
                "Ответьте на вопросы о приоритетах ремонта",
                5,
                startsAt,
                endsAt,
                VerificationKind.SURVEY,
                List.of(new CheckSurveyQuestion(
                        "q1",
                        "Что нужно обновить?",
                        QuestionKind.SINGLE_CHOICE,
                        List.of(
                                new CheckSurveyOption("opt1", "Освещение"),
                                new CheckSurveyOption("opt2", "Скамейки")
                        ),
                        true
                )),
                null,
                null
        );
    }

    public static CheckVersion qr() {
        return new CheckVersion(
                "evt-1",
                1,
                "Субботник в парке Горького",
                "Уборка территории",
                25,
                STARTS_AT,
                ENDS_AT,
                VerificationKind.QR,
                null,
                10,
                null
        );
    }

    public static CheckVersion secretWord() {
        return new CheckVersion(
                "evt-1",
                1,
                "Викторина о Казани",
                "Произнесите секретное слово на стенде",
                10,
                STARTS_AT,
                ENDS_AT,
                VerificationKind.SECRET_WORD,
                null,
                null,
                "КАЗАНЬ"
        );
    }

    public static CheckVersion withEventId(CheckVersion version, String eventId) {
        return new CheckVersion(
                eventId,
                version.version(),
                version.title(),
                version.description(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                version.verificationType(),
                version.surveyQuestions(),
                version.slots(),
                version.secretWord()
        );
    }

    public static CheckVersion withTitle(CheckVersion version, String title) {
        return new CheckVersion(
                version.eventId(),
                version.version(),
                title,
                version.description(),
                version.points(),
                version.startsAt(),
                version.endsAt(),
                version.verificationType(),
                version.surveyQuestions(),
                version.slots(),
                version.secretWord()
        );
    }

    public static CheckVersion withDescription(CheckVersion version, String description) {
        return new CheckVersion(
                version.eventId(),
                version.version(),
                version.title(),
                description,
                version.points(),
                version.startsAt(),
                version.endsAt(),
                version.verificationType(),
                version.surveyQuestions(),
                version.slots(),
                version.secretWord()
        );
    }

    public static CheckVersion withDates(CheckVersion version, Instant startsAt, Instant endsAt) {
        return new CheckVersion(
                version.eventId(),
                version.version(),
                version.title(),
                version.description(),
                version.points(),
                startsAt,
                endsAt,
                version.verificationType(),
                version.surveyQuestions(),
                version.slots(),
                version.secretWord()
        );
    }

    public static CheckVersion withPoints(CheckVersion version, int points) {
        return new CheckVersion(
                version.eventId(),
                version.version(),
                version.title(),
                version.description(),
                points,
                version.startsAt(),
                version.endsAt(),
                version.verificationType(),
                version.surveyQuestions(),
                version.slots(),
                version.secretWord()
        );
    }
}
