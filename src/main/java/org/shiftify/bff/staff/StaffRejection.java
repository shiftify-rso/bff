package org.shiftify.bff.staff;

import org.jspecify.annotations.Nullable;

/** staff answered with a 4xx: the request was wrong or not allowed, so retrying won't help. */
public class StaffRejection extends RuntimeException {
    private final int status;
    private final @Nullable String field;
    private final @Nullable String code;

    public StaffRejection(int status, String detail, @Nullable String field, @Nullable String code) {
        super(detail);
        this.status = status;
        this.field = field;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public @Nullable String field() {
        return field;
    }

    public @Nullable String code() {
        return code;
    }
}
