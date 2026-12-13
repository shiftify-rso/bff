package org.shiftify.bff.graphql;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.jspecify.annotations.Nullable;
import org.shiftify.bff.downstream.DownstreamRejection;
import org.shiftify.bff.downstream.DownstreamUnavailable;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

/** Turns the services' answers into GraphQL errors as bff/contracts/schema.graphql describes them. */
@Component
class DownstreamErrorResolver extends DataFetcherExceptionResolverAdapter {
    @Override
    protected @Nullable GraphQLError resolveToSingleError(Throwable error, DataFetchingEnvironment env) {
        if (error instanceof DownstreamRejection rejection) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(type(rejection.status()))
                    .message(rejection.getMessage())
                    .extensions(rejection.extensions())
                    .build();
        }
        if (error instanceof DownstreamUnavailable unavailable) {
            return unavailable(env, unavailable.service());
        }
        if (error instanceof CallNotPermittedException open) {
            return unavailable(env, open.getCausingCircuitBreakerName());
        }
        if (error instanceof BulkheadFullException) {
            return unavailable(env, "requested");
        }
        if (error instanceof InvalidArgument) {
            return GraphqlErrorBuilder.newError(env).errorType(ErrorType.BAD_REQUEST).message(error.getMessage()).build();
        }
        return null;
    }

    private static ErrorType type(int status) {
        return switch (status) {
            case 401 -> ErrorType.UNAUTHORIZED;
            case 403 -> ErrorType.FORBIDDEN;
            case 404 -> ErrorType.NOT_FOUND;
            default -> ErrorType.BAD_REQUEST;
        };
    }

    private static GraphQLError unavailable(DataFetchingEnvironment env, String service) {
        return GraphqlErrorBuilder.newError(env)
                .errorType(ErrorType.INTERNAL_ERROR)
                .message("The " + service + " service is unavailable. Try again shortly.")
                .build();
    }
}
