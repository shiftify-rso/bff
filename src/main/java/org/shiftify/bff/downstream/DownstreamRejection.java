package org.shiftify.bff.downstream;

import java.util.Map;

/**
 * A service answered with a 4xx: the request was wrong or not allowed, so retrying won't help. The extensions
 * (field in the GraphQL input's names, code, …) go to the GraphQL error as they are.
 */
public class DownstreamRejection extends RuntimeException {
    private final int status;
    private final Map<String, Object> extensions;

    public DownstreamRejection(int status, String detail, Map<String, Object> extensions) {
        super(detail);
        this.status = status;
        this.extensions = Map.copyOf(extensions);
    }

    public int status() {
        return status;
    }

    public Map<String, Object> extensions() {
        return extensions;
    }
}
