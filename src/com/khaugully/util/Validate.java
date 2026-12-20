package com.khaugully.util;

import com.khaugully.failure.InvalidInputException;
import java.util.Locale;

/** Argument checks shared by constructors ("construction is the gatekeeper"). */
public final class Validate {
    private Validate() {}

    public static String notBlank(String value, String field) {
        if (value == null || value.isBlank())
            throw new InvalidInputException(field + " must not be blank");
        return value.trim();
    }

    /** Normalises (trim + upper-case) and checks that an id looks like PREFIX followed by digits. */
    public static String id(String raw, char prefix, String kind) {
        String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!v.matches(prefix + "\\d+"))
            throw new InvalidInputException(
                    "'%s' is not a valid %s (expected %c followed by digits, e.g. %c1)".formatted(raw, kind, prefix, prefix));
        return v;
    }
}
