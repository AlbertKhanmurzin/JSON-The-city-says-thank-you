package ru.kazan.citythanks.participation.domain.confirmation;

/**
 * Секретное слово не совпало или не было передано.
 */
public class InvalidSecretWordException extends RuntimeException {

    public InvalidSecretWordException() {
        super("Неверное секретное слово");
    }
}
