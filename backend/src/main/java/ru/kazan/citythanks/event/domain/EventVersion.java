package ru.kazan.citythanks.event.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Неизменяемая версия мероприятия. Создаётся при создании мероприятия и при каждой правке.
 */
public record EventVersion(
        String eventId,
        int version,
        Instant createdAt,
        String createdBy,
        String title,
        String description,
        String imageUrl,
        int points,
        Instant startsAt,
        Instant endsAt,
        VerificationType verificationType,
        List<SurveyQuestion> surveyQuestions,
        Integer slots,
        String secretWord
) {

    public static final int MAX_IMAGE_URL_LENGTH = 2048;
    public static final int MAX_SECRET_WORD_LENGTH = 100;

    public EventVersion {
        requireText(eventId, "eventId");
        if (version < 1) {
            throw new IllegalArgumentException("version должна быть не меньше 1");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        requireText(createdBy, "createdBy");
        requireValue(title, "title");
        requireValue(description, "description");
        if (points <= 0) {
            throw new IllegalArgumentException("points должен быть положительным");
        }
        requireValue(startsAt, "startsAt");
        requireValue(endsAt, "endsAt");
        requireValue(verificationType, "verificationType");
        imageUrl = normalizeImageUrl(imageUrl);
        secretWord = normalizeSecretWord(secretWord);

        if (surveyQuestions != null) {
            surveyQuestions = List.copyOf(surveyQuestions);
        }

        switch (verificationType) {
            case SURVEY -> {
                if (surveyQuestions == null) {
                    throw new IllegalArgumentException("Для SURVEY обязательны surveyQuestions");
                }
                if (slots != null) {
                    throw new IllegalArgumentException("Для SURVEY slots должен быть null");
                }
                if (secretWord != null) {
                    throw new IllegalArgumentException("Для SURVEY secretWord должен быть null");
                }
            }
            case QR -> {
                if (slots == null || slots < 1) {
                    throw new IllegalArgumentException("Для QR slots должен быть не меньше 1");
                }
                if (surveyQuestions != null) {
                    throw new IllegalArgumentException("Для QR surveyQuestions должен быть null");
                }
                if (secretWord != null) {
                    throw new IllegalArgumentException("Для QR secretWord должен быть null");
                }
            }
            case SECRET_WORD -> {
                if (secretWord == null) {
                    throw new IllegalArgumentException("Для SECRET_WORD secretWord обязателен");
                }
                if (slots == null || slots < 1) {
                    throw new IllegalArgumentException("Для SECRET_WORD slots должен быть не меньше 1");
                }
                if (surveyQuestions != null) {
                    throw new IllegalArgumentException("Для SECRET_WORD surveyQuestions должен быть null");
                }
                if (duplicatesSecretWord(title, secretWord) || duplicatesSecretWord(description, secretWord)) {
                    throw new IllegalArgumentException(
                            "secretWord не должен дублироваться в title или description");
                }
            }
        }
    }

    private static String normalizeImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        String trimmed = imageUrl.trim();
        if (trimmed.length() > MAX_IMAGE_URL_LENGTH) {
            throw new IllegalArgumentException("imageUrl не должен превышать " + MAX_IMAGE_URL_LENGTH + " символов");
        }
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (!uri.isAbsolute() || uri.getHost() == null
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                throw new IllegalArgumentException("imageUrl должен быть абсолютным http(s) URL");
            }
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("imageUrl должен быть абсолютным http(s) URL");
        }
        return trimmed;
    }

    private static String normalizeSecretWord(String secretWord) {
        if (secretWord == null) {
            return null;
        }
        String trimmed = secretWord.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("secretWord не должен быть пустым");
        }
        if (trimmed.length() > MAX_SECRET_WORD_LENGTH) {
            throw new IllegalArgumentException("secretWord не должен превышать " + MAX_SECRET_WORD_LENGTH + " символов");
        }
        return trimmed;
    }

    private static boolean duplicatesSecretWord(String publicText, String secretWord) {
        return normalizeForComparison(publicText).contains(normalizeForComparison(secretWord));
    }

    private static String normalizeForComparison(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не должно быть пустым");
        }
    }

    private static void requireValue(Object value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("Поле " + field + " обязательно");
        }
    }
}
