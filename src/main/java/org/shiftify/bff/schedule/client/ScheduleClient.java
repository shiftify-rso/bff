package org.shiftify.bff.schedule.client;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.shiftify.bff.downstream.Downstream;
import org.shiftify.bff.schedule.client.ScheduleBodies.AssignmentBody;
import org.shiftify.bff.schedule.client.ScheduleBodies.AssignmentChangeBody;
import org.shiftify.bff.schedule.client.ScheduleBodies.NewAssignment;
import org.shiftify.bff.schedule.client.ScheduleBodies.NewSchedule;
import org.shiftify.bff.schedule.client.ScheduleBodies.NewShift;
import org.shiftify.bff.schedule.client.ScheduleBodies.ScheduleBody;
import org.shiftify.bff.schedule.client.ScheduleBodies.ShiftBody;
import org.shiftify.bff.schedule.client.ScheduleBodies.ShiftChangeBody;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Calls schedule with the caller's own access token; schedule takes the organization and roles from it. Reads are
 * retried; edits aren't, since a retry after a lost answer could assign twice or report its own edit as a conflict.
 */
public class ScheduleClient {
    static final String SCHEDULE = "schedule";

    private final RestClient rest;

    ScheduleClient(RestClient rest) {
        this.rest = rest;
    }

    @Retry(name = SCHEDULE)
    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public List<ScheduleBody> list(String accessToken) {
        return Downstream.call(SCHEDULE, () -> rest.get()
                .uri("/v1/schedules")
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(new ParameterizedTypeReference<List<ScheduleBody>>() { }));
    }

    @Retry(name = SCHEDULE)
    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public ScheduleBody get(String accessToken, String scheduleId) {
        return Downstream.call(SCHEDULE, () -> rest.get()
                .uri("/v1/schedules/{id}", scheduleId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(ScheduleBody.class));
    }

    @Retry(name = SCHEDULE)
    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public List<ShiftBody> shifts(String accessToken, String scheduleId) {
        return Downstream.call(SCHEDULE, () -> rest.get()
                .uri("/v1/schedules/{id}/shifts", scheduleId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(new ParameterizedTypeReference<List<ShiftBody>>() { }));
    }

    @Retry(name = SCHEDULE)
    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public List<AssignmentBody> assignments(String accessToken, String scheduleId) {
        return Downstream.call(SCHEDULE, () -> rest.get()
                .uri("/v1/schedules/{id}/assignments", scheduleId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(new ParameterizedTypeReference<List<AssignmentBody>>() { }));
    }

    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public ScheduleBody create(String accessToken, NewSchedule schedule) {
        return Downstream.call(SCHEDULE, () -> rest.post()
                .uri("/v1/schedules")
                .headers(headers -> headers.setBearerAuth(accessToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(schedule)
                .retrieve()
                .body(ScheduleBody.class));
    }

    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public ShiftChangeBody addShift(String accessToken, String scheduleId, NewShift shift) {
        return Downstream.call(SCHEDULE, () -> rest.post()
                .uri("/v1/schedules/{id}/shifts", scheduleId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(shift)
                .retrieve()
                .body(ShiftChangeBody.class));
    }

    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public AssignmentChangeBody assign(String accessToken, String scheduleId, String shiftId, NewAssignment assignment) {
        return Downstream.call(SCHEDULE, () -> rest.post()
                .uri("/v1/schedules/{id}/shifts/{shift}/assignments", scheduleId, shiftId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(assignment)
                .retrieve()
                .body(AssignmentChangeBody.class));
    }

    @CircuitBreaker(name = SCHEDULE)
    @Bulkhead(name = SCHEDULE)
    public AssignmentChangeBody unassign(String accessToken, String scheduleId, String assignmentId) {
        return Downstream.call(SCHEDULE, () -> rest.delete()
                .uri("/v1/schedules/{id}/assignments/{assignment}", scheduleId, assignmentId)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(AssignmentChangeBody.class));
    }
}
