package org.shiftify.bff.availability.client;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.jspecify.annotations.Nullable;
import org.shiftify.bff.downstream.Downstream;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Calls availability with the caller's own access token; availability takes the organization and the employee from
 * it. The save isn't retried: with If-Match, a retry after a lost answer would report its own save as stale.
 */
public class AvailabilityClient {
    static final String AVAILABILITY = "availability";
    static final int BATCH = 100;

    private final RestClient rest;

    AvailabilityClient(RestClient rest) {
        this.rest = rest;
    }

    @Retry(name = AVAILABILITY)
    @CircuitBreaker(name = AVAILABILITY)
    @Bulkhead(name = AVAILABILITY)
    public WeekBody mine(String accessToken) {
        return Downstream.call(AVAILABILITY, () -> rest.get()
                .uri("/v1/availability/me")
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(WeekBody.class));
    }

    @Retry(name = AVAILABILITY)
    @CircuitBreaker(name = AVAILABILITY)
    @Bulkhead(name = AVAILABILITY)
    public WeekBody ofEmployee(String accessToken, String employeeId) {
        return Downstream.call(AVAILABILITY, () -> rest.get()
                .uri("/v1/availability/employees/{id}", employeeId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(WeekBody.class));
    }

    /** Weeks of several employees, in the order of {@code employeeIds}; availability takes 100 ids per call. */
    @Retry(name = AVAILABILITY)
    @CircuitBreaker(name = AVAILABILITY)
    @Bulkhead(name = AVAILABILITY)
    public List<WeekBody> ofEmployees(String accessToken, List<String> employeeIds) {
        var weeks = new ArrayList<WeekBody>();
        for (int from = 0; from < employeeIds.size(); from += BATCH) {
            var ids = String.join(",", employeeIds.subList(from, Math.min(employeeIds.size(), from + BATCH)));
            var batch = Downstream.call(AVAILABILITY, () -> rest.get()
                    .uri(uri -> uri.path("/v1/availability/employees").queryParam("ids", ids).build())
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(WeekBatchBody.class));
            weeks.addAll(batch.employees());
        }
        return weeks;
    }

    @CircuitBreaker(name = AVAILABILITY)
    @Bulkhead(name = AVAILABILITY)
    public WeekBody replaceMine(String accessToken, List<WeekBody.SlotBody> slots, @Nullable Integer expectedVersion) {
        return Downstream.call(AVAILABILITY, () -> rest.put()
                .uri("/v1/availability/me")
                .headers(headers -> {
                    headers.setBearerAuth(accessToken);
                    if (expectedVersion != null) {
                        headers.setIfMatch("\"" + expectedVersion + "\"");
                    }
                })
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("slots", slots))
                .retrieve()
                .body(WeekBody.class));
    }
}
