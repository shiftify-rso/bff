package org.shiftify.bff.graphql;

public class InvalidArgument extends RuntimeException {
    public InvalidArgument(String message) {
        super(message);
    }
}
