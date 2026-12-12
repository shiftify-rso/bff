package org.shiftify.bff.staff;

/** staff couldn't answer: a 5xx, a timeout or no connection. Safe to retry for reads. */
public class StaffUnavailable extends RuntimeException {
    public StaffUnavailable(String message, Throwable cause) {
        super(message, cause);
    }

    public StaffUnavailable(String message) {
        super(message);
    }
}
