package org.shiftify.bff.graphql;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.jspecify.annotations.Nullable;
import org.shiftify.bff.staff.StaffRejection;
import org.shiftify.bff.staff.StaffUnavailable;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Turns staff's answers into GraphQL errors as bff/contracts/schema.graphql describes them. */
@Component
class StaffErrorResolver extends DataFetcherExceptionResolverAdapter {
    @Override
    protected @Nullable GraphQLError resolveToSingleError(Throwable error, DataFetchingEnvironment env) {
        if (error instanceof StaffRejection rejection) {
            return rejected(rejection, env);
        }
        if (error instanceof StaffUnavailable || error instanceof CallNotPermittedException
                || error instanceof BulkheadFullException) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.INTERNAL_ERROR)
                    .message("The staff service is unavailable. Try again shortly.")
                    .build();
        }
        if (error instanceof InvalidArgument) {
            return GraphqlErrorBuilder.newError(env).errorType(ErrorType.BAD_REQUEST).message(error.getMessage()).build();
        }
        return null;
    }

    private static GraphQLError rejected(StaffRejection rejection, DataFetchingEnvironment env) {
        ErrorType type = switch (rejection.status()) {
            case 401 -> ErrorType.UNAUTHORIZED;
            case 403 -> ErrorType.FORBIDDEN;
            case 404 -> ErrorType.NOT_FOUND;
            default -> ErrorType.BAD_REQUEST;
        };
        Map<String, Object> extensions = new LinkedHashMap<>();
        if (rejection.field() != null) {
            extensions.put("field", rejection.field());
        }
        if (rejection.code() != null) {
            extensions.put("code", rejection.code());
        }
        return GraphqlErrorBuilder.newError(env)
                .errorType(type)
                .message(rejection.getMessage())
                .extensions(extensions)
                .build();
    }
}
