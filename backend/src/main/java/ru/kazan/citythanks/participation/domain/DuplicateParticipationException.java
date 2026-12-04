package ru.kazan.citythanks.participation.domain;

/**
 * Нарушение уникальности участия (eventId, userId).
 */
public class DuplicateParticipationException extends RuntimeException {

    public DuplicateParticipationException(String eventId, String userId) {
        super("Участие уже существует: eventId=" + eventId + ", userId=" + userId);
    }
}
