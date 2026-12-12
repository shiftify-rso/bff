package org.shiftify.bff.employee;

import java.util.Locale;

public enum Seniority {
    INTERN, JUNIOR, MID, SENIOR;

    String toStaff() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Seniority fromStaff(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
