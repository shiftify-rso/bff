package org.shiftify.bff.availability;

import java.util.Locale;

public enum Weekday {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    String toService() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Weekday fromService(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
