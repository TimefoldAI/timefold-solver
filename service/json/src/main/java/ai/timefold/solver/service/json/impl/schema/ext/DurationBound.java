package ai.timefold.solver.service.json.impl.schema.ext;

import java.time.Duration;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Supported bound values for the {@code x-durationBound} OpenAPI schema extension.
 */
public enum DurationBound {

    NON_NEGATIVE("nonNegative", "non-negative"),
    POSITIVE("positive", "positive"),
    NON_POSITIVE("nonPositive", "non-positive"),
    NEGATIVE("negative", "negative");

    private final String keywordValue;
    private final String description;

    DurationBound(String keywordValue, String description) {
        this.keywordValue = keywordValue;
        this.description = description;
    }

    public String keywordValue() {
        return keywordValue;
    }

    public String description() {
        return description;
    }

    public boolean isSatisfiedBy(Duration duration) {
        return switch (this) {
            case NON_NEGATIVE -> !duration.isNegative();
            case POSITIVE -> !duration.isNegative() && !duration.isZero();
            case NON_POSITIVE -> duration.isNegative() || duration.isZero();
            case NEGATIVE -> duration.isNegative();
        };
    }

    public static DurationBound fromValue(String value) {
        for (DurationBound bound : values()) {
            if (bound.keywordValue.equals(value)) {
                return bound;
            }
        }
        throw new IllegalArgumentException(
                "The '%s' extension value (%s) is invalid. Supported values are: %s."
                        .formatted(DurationBoundKeyword.KEYWORD, value, allowedValues()));
    }

    public static String allowedValues() {
        return Arrays.stream(values())
                .map(DurationBound::keywordValue)
                .collect(Collectors.joining(", "));
    }
}
