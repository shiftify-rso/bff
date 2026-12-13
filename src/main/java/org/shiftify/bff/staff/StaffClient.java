package org.shiftify.bff.staff;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.jspecify.annotations.Nullable;
import org.shiftify.bff.downstream.Downstream;
import org.shiftify.bff.downstream.DownstreamRejection;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Calls staff with the caller's own access token, so staff checks the real user's role and organization.
 */
public class StaffClient {
    static final String STAFF = "staff";

    private final RestClient rest;

    StaffClient(RestClient rest) {
        this.rest = rest;
    }

    @Retry(name = STAFF)
    @CircuitBreaker(name = STAFF)
    @Bulkhead(name = STAFF)
    public StaffEmployeePage listEmployees(String accessToken, int limit, @Nullable String cursor) {
        return call(() -> rest.get()
                .uri(uri -> uri.path("/v1/employees")
                        .queryParam("limit", limit)
                        .queryParamIfPresent("cursor", Optional.ofNullable(cursor))
                        .build())
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(StaffEmployeePage.class));
    }

    @Retry(name = STAFF)
    @CircuitBreaker(name = STAFF)
    @Bulkhead(name = STAFF)
    public Optional<StaffEmployee> getEmployee(String accessToken, String id) {
        try {
            return Optional.of(call(() -> rest.get()
                    .uri("/v1/employees/{id}", id)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(StaffEmployee.class)));
        } catch (DownstreamRejection rejection) {
            if (rejection.status() == 404) {
                return Optional.empty();
            }
            throw rejection;
        }
    }

    @CircuitBreaker(name = STAFF)
    @Bulkhead(name = STAFF)
    public StaffEmployee createEmployee(String accessToken, NewStaffEmployee employee, @Nullable String idempotencyKey) {
        return call(() -> rest.post()
                .uri("/v1/employees")
                .headers(headers -> {
                    headers.setBearerAuth(accessToken);
                    if (idempotencyKey != null) {
                        headers.set("Idempotency-Key", idempotencyKey);
                    }
                })
                .contentType(MediaType.APPLICATION_JSON)
                .body(employee)
                .retrieve()
                .body(StaffEmployee.class));
    }

    /** staff names fields in snake_case (contract_hours_per_week); the GraphQL input uses camelCase. */
    static String inputName(String staffField) {
        return switch (staffField) {
            case "limit" -> "first";
            case "cursor" -> "after";
            default -> Downstream.camelCase(staffField);
        };
    }

    private static <T> T call(Supplier<@Nullable T> request) {
        return Downstream.call(STAFF, request);
    }
}
