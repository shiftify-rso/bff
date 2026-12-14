package org.shiftify.bff.schedule;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.shiftify.bff.FakeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.client.HttpSyncGraphQlClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ScheduleGraphQlTest.TestTokens.class)
class ScheduleGraphQlTest {
    private static final FakeService SCHEDULE = new FakeService();

    private static final String DRAFT = """
            {"id":"s-1","department_ids":[],"period_start":"2026-12-14","period_end":"2026-12-20","status":"draft",
             "version":3,"published_at":null,
             "validation":{"status":"violations","can_publish":false,"validated_at":"2026-12-14T10:00:00+01:00",
               "violations":[{"rule_id":"default:max_hours_per_week","rule_type":"max_hours_per_week","hard":true,
                 "employee_id":"e-1","shift_id":"sh-1","message":"46.0 h in the week of Mon 2026-12-14 exceeds 40 h"}]}}
            """;
    private static final String SHIFTS = """
            [{"id":"sh-1","schedule_id":"s-1","starts_at":"2026-12-14T22:00:00+01:00","ends_at":"2026-12-15T06:00:00+01:00",
              "department_id":null,"slots":[{"position_id":"p-1","count":2}]}]
            """;
    private static final String ASSIGNMENTS = """
            [{"id":"a-1","schedule_id":"s-1","shift_id":"sh-1","position_id":"p-1","employee_id":"e-1","locked":false}]
            """;
    private static final String ASSIGNED = """
            {"assignment":{"id":"a-2","schedule_id":"s-1","shift_id":"sh-1","position_id":"p-1","employee_id":"e-2","locked":false},
             "version":4,"validation":{"status":"unavailable","can_publish":false,"violations":[],"validated_at":null}}
            """;

    @LocalServerPort
    int port;
    @Autowired
    JsonMapper json;

    @DynamicPropertySource
    static void schedule(DynamicPropertyRegistry properties) {
        properties.add("shiftify.schedule.base-url", SCHEDULE::url);
    }

    @BeforeEach
    void reset() {
        SCHEDULE.reset();
    }

    @Test
    void readsAScheduleWithItsShiftsAndAssignments() {
        SCHEDULE.respond(200, DRAFT);
        SCHEDULE.respond(200, SHIFTS);
        SCHEDULE.respond(200, ASSIGNMENTS);

        var response = as("manager").document("""
                { schedule(id: "s-1") { status version
                    validation { status canPublish violations { ruleType hard message } }
                    shifts { startsAt endsAt departmentId slots { positionId count } }
                    assignments { employeeId shiftId } } }
                """).executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(response.field("schedule.status").toEntity(String.class)).isEqualTo("DRAFT");
        assertThat(response.field("schedule.validation.status").toEntity(String.class)).isEqualTo("VIOLATIONS");
        assertThat(response.field("schedule.validation.violations[0].ruleType").toEntity(String.class))
                .isEqualTo("max_hours_per_week");
        assertThat(response.field("schedule.shifts[0].slots[0].count").toEntity(Integer.class)).isEqualTo(2);
        assertThat(response.field("schedule.assignments[0].employeeId").toEntity(String.class)).isEqualTo("e-1");
        assertThat(SCHEDULE.requests()).extracting(FakeService.Request::target).containsExactlyInAnyOrder(
                "/v1/schedules/s-1", "/v1/schedules/s-1/shifts", "/v1/schedules/s-1/assignments");
        assertThat(SCHEDULE.requests().getFirst().header("Authorization")).isEqualTo("Bearer manager");
    }

    @Test
    void aScheduleTheCallerCantSeeIsNull() {
        SCHEDULE.respond(404, """
                {"status":404,"detail":"There is no such schedule in your organization.","code":"SCHEDULE_NOT_FOUND"}
                """);

        var response = as("employee").document("{ schedule(id: \"s-1\") { id } }").executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat((Object) response.field("schedule").getValue()).isNull();
    }

    @Test
    void addsAShiftWithServiceNamesAndKeepsTheFieldOfAnError() {
        SCHEDULE.respond(400, """
                {"status":400,"detail":"A shift must start within the schedule period.","code":"SHIFT_OUTSIDE_PERIOD","field":"starts_at"}
                """);

        var response = as("manager").document("""
                mutation Add($input: ShiftInput!) { addShift(scheduleId: "s-1", input: $input) { version } }
                """).variable("input", Map.of("startsAt", "2026-12-21T08:00:00+01:00", "endsAt", "2026-12-21T16:00:00+01:00",
                "slots", List.of(Map.of("positionId", "p-1", "count", 1)))).executeSync();

        assertThat(response.getErrors().getFirst().getExtensions())
                .containsEntry("classification", "BAD_REQUEST")
                .containsEntry("code", "SHIFT_OUTSIDE_PERIOD")
                .containsEntry("field", "startsAt");
        var sent = SCHEDULE.requests().getFirst();
        assertThat(sent.target()).isEqualTo("/v1/schedules/s-1/shifts");
        assertThat(json.readValue(sent.body(), new TypeReference<Map<String, Object>>() { })).containsEntry(
                "starts_at", "2026-12-21T08:00:00+01:00").containsEntry("slots", List.of(Map.of("position_id", "p-1", "count", 1)));
    }

    @Test
    void anAssignmentIsNotRetriedAndCarriesItsValidation() {
        SCHEDULE.respond(201, ASSIGNED);

        var response = as("manager").document("""
                mutation { assignEmployee(scheduleId: "s-1", shiftId: "sh-1", positionId: "p-1", employeeId: "e-2") {
                    assignment { id } version validation { status canPublish } } }
                """).executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(response.field("assignEmployee.version").toEntity(Integer.class)).isEqualTo(4);
        assertThat(response.field("assignEmployee.validation.status").toEntity(String.class)).isEqualTo("UNAVAILABLE");
        assertThat(SCHEDULE.requests()).singleElement().satisfies(sent -> {
            assertThat(sent.method()).isEqualTo("POST");
            assertThat(sent.target()).isEqualTo("/v1/schedules/s-1/shifts/sh-1/assignments");
        });

        SCHEDULE.reset();
        var failed = as("manager").document("""
                mutation { assignEmployee(scheduleId: "s-1", shiftId: "sh-1", positionId: "p-1", employeeId: "e-2") { version } }
                """).executeSync();
        assertThat(failed.getErrors().getFirst().getMessage()).contains("schedule service is unavailable");
        assertThat(SCHEDULE.requests()).hasSize(1);
    }

    @Test
    void employeesCantEdit() {
        var response = as("employee").document("""
                mutation { createSchedule(input: {periodStart: "2026-12-14", periodEnd: "2026-12-20"}) { id } }
                """).executeSync();

        assertThat(response.getErrors().getFirst().getExtensions()).containsEntry("classification", "FORBIDDEN");
        assertThat(SCHEDULE.requests()).isEmpty();
    }

    private HttpSyncGraphQlClient as(String role) {
        return HttpSyncGraphQlClient.builder(RestClient.create())
                .url("http://localhost:" + port + "/graphql")
                .header("Authorization", "Bearer " + role)
                .build();
    }

    @TestConfiguration
    static class TestTokens {
        @Bean
        JwtDecoder testJwtDecoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "RS256").subject("test-" + token)
                    .claim("realm_access", Map.of("roles", List.of(token)))
                    .claim("org_id", "0b9f7c1e-5d3a-4e2b-9a41-6c8d2f7e1a35")
                    .build();
        }
    }
}
