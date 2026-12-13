package org.shiftify.bff.availability;

import java.util.Locale;

public enum AvailabilityKind {
    UNAVAILABLE, PREFER_NOT, PREFER;

    String toService() {
        return name().toLowerCase(Locale.ROOT);
    }

    static AvailabilityKind fromService(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
