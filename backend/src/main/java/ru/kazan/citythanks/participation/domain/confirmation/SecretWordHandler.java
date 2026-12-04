package ru.kazan.citythanks.participation.domain.confirmation;

import ru.kazan.citythanks.participation.domain.VerificationKind;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Сравнение секретного слова без учёта регистра и лишних пробелов.
 */
public class SecretWordHandler implements ParticipationHandler {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    @Override
    public VerificationKind verificationType() {
        return VerificationKind.SECRET_WORD;
    }

    @Override
    public ParticipationConfirmation confirm(ConfirmationContext context, ParticipationRequest request) {
        String expected = normalize(context.secretWord());
        String actual = normalize(request.secretWord());
        if (expected == null || actual == null || !expected.equals(actual)) {
            throw new InvalidSecretWordException();
        }
        return new ParticipationConfirmation(List.of());
    }

    static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return WHITESPACE.matcher(trimmed).replaceAll(" ").toLowerCase(Locale.ROOT);
    }
}
