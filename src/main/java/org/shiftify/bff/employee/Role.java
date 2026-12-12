package org.shiftify.bff.employee;

import java.util.Locale;

public enum Role {
    ADMIN, MANAGER, EMPLOYEE;

    String toStaff() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Role fromStaff(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
