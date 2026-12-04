package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventApi;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.event.api.EventView;
import ru.kazan.citythanks.moderation.api.ModerationApi;
import ru.kazan.citythanks.moderation.api.ModerationStatus;
import ru.kazan.citythanks.participation.domain.SurveyAnswer;
import ru.kazan.citythanks.participation.domain.VerificationKind;
import ru.kazan.citythanks.participation.domain.confirmation.ConfirmationContext;
import ru.kazan.citythanks.participation.domain.confirmation.InvalidSecretWordException;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationConfirmation;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandler;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationHandlerRegistry;
import ru.kazan.citythanks.participation.domain.confirmation.ParticipationRequest;
import ru.kazan.citythanks.participation.domain.confirmation.SurveyValidationException;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Подтверждение участия жителя через реестр стратегий: опрос и секретное слово.
 */
@Service
public class ParticipationCommandService {

    private final EventApi eventApi;
    private final ModerationApi moderationApi;
    private final ParticipationRepository participationRepository;
    private final ParticipationHandlerRegistry handlerRegistry;
    private final ParticipationRecorder participationRecorder;
    private final Clock clock;

    public ParticipationCommandService(
            EventApi eventApi,
            ModerationApi moderationApi,
            ParticipationRepository participationRepository,
            ParticipationHandlerRegistry handlerRegistry,
            ParticipationRecorder participationRecorder,
            Clock clock
    ) {
        this.eventApi = eventApi;
        this.moderationApi = moderationApi;
        this.participationRepository = participationRepository;
        this.handlerRegistry = handlerRegistry;
        this.participationRecorder = participationRecorder;
        this.clock = clock;
    }

    public ParticipationResult submitSurvey(String eventId, String userId, List<SurveyAnswer> answers) {
        PublishedVersion published = requirePublishedVersion(eventId);
        if (verificationType(published.version()) != VerificationKind.SURVEY) {
            throw new ApiException(ErrorCode.CONFLICT, "Мероприятие не является опросом");
        }
        requireWindow(published.version());
        requireNotParticipated(eventId, userId);

        ParticipationHandler handler = requireHandler(VerificationKind.SURVEY);
        ParticipationConfirmation confirmation;
        try {
            confirmation = handler.confirm(
                    confirmationContext(published.version()),
                    ParticipationRequest.survey(answers)
            );
        } catch (SurveyValidationException exception) {
            if (exception.hasMissingRequiredAnswers()) {
                throw new ApiException(
                        ErrorCode.INCOMPLETE_SURVEY,
                        "Ответьте на все обязательные вопросы",
                        Map.of("missingQuestionIds", exception.missingQuestionIds())
                );
            }
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Некорректные ответы на вопросы",
                    Map.of("invalidQuestionIds", exception.invalidQuestionIds())
            );
        }
        return participationRecorder.record(published.version(), userId, confirmation.answers());
    }

    public ParticipationResult submitSecretWord(String eventId, String userId, String secretWord) {
        PublishedVersion published = requirePublishedVersion(eventId);
        if (verificationType(published.version()) != VerificationKind.SECRET_WORD) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    "Мероприятие не является подтверждением секретного слова"
            );
        }
        requireWindow(published.version());
        requireNotParticipated(eventId, userId);

        ParticipationHandler handler = requireHandler(VerificationKind.SECRET_WORD);
        try {
            handler.confirm(
                    confirmationContext(published.version()),
                    ParticipationRequest.secretWord(secretWord)
            );
        } catch (InvalidSecretWordException exception) {
            throw new ApiException(ErrorCode.INVALID_SECRET_WORD, "Неверное секретное слово");
        }
        return participationRecorder.record(published.version(), userId, List.of());
    }

    private PublishedVersion requirePublishedVersion(String eventId) {
        EventView event = eventApi.findEvent(eventId)
                .orElseThrow(() -> ApiException.notFound("Мероприятие не найдено"));
        EventVersionView version = eventApi.findVersion(eventId, event.currentVersion())
                .orElseThrow(() -> ApiException.notFound("Версия мероприятия не найдена"));
        if (moderationApi.getInfo(eventId, event.currentVersion()).status() != ModerationStatus.PUBLISHED) {
            throw ApiException.notFound("Мероприятие не найдено");
        }
        return new PublishedVersion(event, version);
    }

    private void requireWindow(EventVersionView version) {
        Instant now = clock.instant();
        if (now.isBefore(version.startsAt()) || now.isAfter(version.endsAt())) {
            throw new ApiException(ErrorCode.WINDOW_CLOSED, "Окно участия закрыто");
        }
    }

    private void requireNotParticipated(String eventId, String userId) {
        if (participationRepository.findByEventIdAndUserId(eventId, userId).isPresent()) {
            throw new ApiException(ErrorCode.ALREADY_PARTICIPATED, "Участие уже подтверждено");
        }
    }

    private ParticipationHandler requireHandler(VerificationKind verificationType) {
        return handlerRegistry.find(verificationType)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.CONFLICT,
                        "Подтверждение этого типа мероприятия недоступно"
                ));
    }

    private static VerificationKind verificationType(EventVersionView version) {
        try {
            return VerificationKind.valueOf(version.verificationType());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.CONFLICT, "Неизвестный тип подтверждения участия");
        }
    }

    private static ConfirmationContext confirmationContext(EventVersionView version) {
        List<ConfirmationContext.Question> questions = version.surveyQuestions() == null
                ? List.of()
                : version.surveyQuestions().stream()
                        .map(question -> new ConfirmationContext.Question(
                                question.id(),
                                question.type(),
                                question.required(),
                                question.options().stream()
                                        .map(EventVersionView.SurveyOptionView::id)
                                        .toList()
                        ))
                        .toList();
        return new ConfirmationContext(
                version.eventId(),
                version.version(),
                questions,
                version.secretWord()
        );
    }

    private record PublishedVersion(EventView event, EventVersionView version) {
    }
}
