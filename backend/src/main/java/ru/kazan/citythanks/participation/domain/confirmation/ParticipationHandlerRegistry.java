package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.VerificationKind;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Реестр стратегий подтверждения по типу мероприятия.
 */
public class ParticipationHandlerRegistry {

    private final Map<VerificationKind, ParticipationHandler> handlers;

    public ParticipationHandlerRegistry(List<ParticipationHandler> handlers) {
        Map<VerificationKind, ParticipationHandler> registered = new EnumMap<>(VerificationKind.class);
        for (ParticipationHandler handler : handlers) {
            if (registered.putIfAbsent(handler.verificationType(), handler) != null) {
                throw new IllegalStateException(
                        "Обработчик для типа " + handler.verificationType() + " уже зарегистрирован");
            }
        }
        this.handlers = Map.copyOf(registered);
    }

    public Optional<ParticipationHandler> find(VerificationKind verificationType) {
        return Optional.ofNullable(handlers.get(verificationType));
    }
}
