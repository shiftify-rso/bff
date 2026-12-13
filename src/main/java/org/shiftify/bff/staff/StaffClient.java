package org.shiftify.bff.staff;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Calls staff with the caller's own access token, so staff checks the real user's role and organization.
 */
public class StaffClient {
    private static final String STAFF = "staff";
    private static final Pattern SNAKE = Pattern.compile("_([a-z])");

    private final RestClient rest;

    StaffClient(RestClient rest) {
        this.rest = rest;
    }

    static RestClient.Builder configure(RestClient.Builder builder, URI baseUrl, JsonMapper json) {
        return builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultStatusHandler(HttpStatusCode::is4xxClientError,
                        (_, response) -> { throw rejection(response, json); })
                .defaultStatusHandler(HttpStatusCode::is5xxServerError,
                        (_, response) -> { throw new StaffUnavailable("staff answered " + response.getStatusCode()); });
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
        } catch (StaffRejection rejection) {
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

    private static <T> T call(Supplier<@Nullable T> request) {
        try {
            T body = request.get();
            if (body == null) {
                throw new StaffUnavailable("staff answered without a body");
            }
            return body;
        } catch (ResourceAccessException unreachable) {
            throw new StaffUnavailable("staff is unreachable", unreachable);
        }
    }

    /** staff names fields in snake_case (contract_hours_per_week); the GraphQL input uses camelCase. */
    static @Nullable String inputName(@Nullable String staffField) {
        if (staffField == null) {
            return null;
        }
        return switch (staffField) {
            case "limit" -> "first";
            case "cursor" -> "after";
            default -> SNAKE.matcher(staffField).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
        };
    }

    private static StaffRejection rejection(ClientHttpResponse response, JsonMapper json) throws IOException {
        int status = response.getStatusCode().value();
        try {
            var problem = json.readValue(response.getBody(), StaffProblem.class);
            var detail = problem.detail() != null ? problem.detail() : "staff rejected the request";
            return new StaffRejection(status, detail, inputName(problem.field()), problem.code());
        } catch (JacksonException unreadable) {
            return new StaffRejection(status, "staff rejected the request", null, null);
        }
    }
}
