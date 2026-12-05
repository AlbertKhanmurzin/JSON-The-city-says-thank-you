package ru.kazan.citythanks.participation.web;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.participation.api.InPersonRegistrationService;
import ru.kazan.citythanks.participation.api.ParticipationCommandService;
import ru.kazan.citythanks.participation.api.ParticipationResult;
import ru.kazan.citythanks.participation.api.RegistrationResult;
import ru.kazan.citythanks.participation.domain.SurveyAnswer;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/events")
public class ParticipationController {

    private final ParticipationCommandService participationCommandService;
    private final InPersonRegistrationService inPersonRegistrationService;
    private final CurrentUserProvider currentUserProvider;

    public ParticipationController(
            ParticipationCommandService participationCommandService,
            InPersonRegistrationService inPersonRegistrationService,
            CurrentUserProvider currentUserProvider
    ) {
        this.participationCommandService = participationCommandService;
        this.inPersonRegistrationService = inPersonRegistrationService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/{id}/survey-submissions")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public ParticipationResult submitSurvey(
            @PathVariable String id,
            @RequestBody SurveySubmissionRequest request
    ) {
        CurrentUser resident = currentUserProvider.currentUser();
        List<SurveyAnswer> answers = new ArrayList<>();
        if (request.answers() != null) {
            for (SurveySubmissionRequest.AnswerRequest answer : request.answers()) {
                if (answer == null) {
                    throw new ApiException(ErrorCode.BAD_REQUEST, "Некорректный ответ в запросе");
                }
                try {
                    answers.add(new SurveyAnswer(answer.questionId(), answer.selectedOptionIds()));
                } catch (IllegalArgumentException exception) {
                    throw new ApiException(ErrorCode.VALIDATION_ERROR, exception.getMessage());
                }
            }
        }
        return participationCommandService.submitSurvey(id, resident.id(), answers);
    }

    @PostMapping("/{id}/secret-word-submissions")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public ParticipationResult submitSecretWord(
            @PathVariable String id,
            @RequestBody SecretWordSubmissionRequest request
    ) {
        CurrentUser resident = currentUserProvider.currentUser();
        return participationCommandService.submitSecretWord(id, resident.id(), request.secretWord());
    }

    @PostMapping("/{id}/registrations")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public RegistrationResult register(@PathVariable String id) {
        CurrentUser resident = currentUserProvider.currentUser();
        return inPersonRegistrationService.register(id, resident.id());
    }

    @DeleteMapping("/{id}/registrations/me")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public RegistrationResult cancelRegistration(@PathVariable String id) {
        CurrentUser resident = currentUserProvider.currentUser();
        return inPersonRegistrationService.cancel(id, resident.id());
    }
}
