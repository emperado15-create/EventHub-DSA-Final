package eventhub.util;

import java.util.regex.Pattern;

/**
 * Input validation helpers shared by the model and the services.
 * Every method throws IllegalArgumentException with a user-readable message,
 * so the service layer can turn it into a Result for the GUI.
 */
public final class Validators {
    /** Identifiers use a restricted alphabet, so the '|' separator of composite keys can never appear in them. */
    private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,30}");

    private Validators() { }

    public static String requireId(String label, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String trimmed = value.trim();
        if (!ID_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(label
                    + " may contain only letters, digits, '.', '_' or '-' (maximum 30 characters).");
        }
        return trimmed;
    }

    public static String requireText(String label, String value, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    /** Optional text: null becomes an empty string. */
    public static String optionalText(String label, String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    public static int requirePositive(String label, int value) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " must be a positive whole number.");
        }
        return value;
    }
}
