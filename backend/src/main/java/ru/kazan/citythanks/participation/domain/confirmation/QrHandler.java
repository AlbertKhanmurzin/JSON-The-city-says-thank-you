package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.VerificationKind;

import java.util.List;

/**
 * QR подтверждается валидным токеном и записью/walk-in; проверки токена выполняет сервис.
 * Обработчик фиксирует тип и возвращает пустое подтверждение без ответов на вопросы.
 */
public class QrHandler implements ParticipationHandler {

    @Override
    public VerificationKind verificationType() {
        return VerificationKind.QR;
    }

    @Override
    public ParticipationConfirmation confirm(ConfirmationContext context, ParticipationRequest request) {
        return new ParticipationConfirmation(List.of());
    }
}
