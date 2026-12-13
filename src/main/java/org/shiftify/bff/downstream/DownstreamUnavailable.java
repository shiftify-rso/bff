package org.shiftify.bff.downstream;

/** A service couldn't answer: a 5xx, a timeout or no connection. Safe to retry for reads. */
public class DownstreamUnavailable extends RuntimeException {
    private final String service;

    public DownstreamUnavailable(String service, String message, Throwable cause) {
        super(message, cause);
        this.service = service;
    }

    public DownstreamUnavailable(String service, String message) {
        super(message);
        this.service = service;
    }

    public String service() {
        return service;
    }
}
