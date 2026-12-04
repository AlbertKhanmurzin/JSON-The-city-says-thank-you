package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.VerificationKind;

/**
 * Стратегия подтверждения участия для одного verificationType.
 */
public interface ParticipationHandler {

    VerificationKind verificationType();

    ParticipationConfirmation confirm(ConfirmationContext context, ParticipationRequest request);
}
