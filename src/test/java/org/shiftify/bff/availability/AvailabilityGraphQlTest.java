package org.shiftify.bff.availability;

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
@Import(AvailabilityGraphQlTest.TestTokens.class)
class AvailabilityGraphQlTest {
    private static final FakeService AVAILABILITY = new FakeService();

    private static final String MINE = """
            { myAvailability { employeeId version updatedAt slots { day start end kind } } }
            """;
    private static final String SET = """
            mutation Set($slots: [AvailabilitySlotInput!]!, $expectedVersion: Int) {
              setMyAvailability(slots: $slots, expectedVersion: $expectedVersion) { version slots { day start end kind } }
            }
            """;
    private static final String WEEK = """
            {"employee_id":"e-1","version":3,"updated_at":"2026-12-13T19:40:12Z",
             "slots":[{"day":"monday","start":"08:00","end":"16:00","kind":"prefer"},
                      {"day":"saturday","start":"00:00","end":"24:00","kind":"unavailable"}]}
            """;

    @LocalServerPort
    int port;
    @Autowired
    JsonMapper json;

    @DynamicPropertySource
    static void availability(DynamicPropertyRegistry properties) {
        properties.add("shiftify.availability.base-url", AVAILABILITY::url);
    }

    @BeforeEach
    void reset() {
        AVAILABILITY.reset();
    }

    @Test
    void readsTheCallersWeekWithTheirToken() {
        AVAILABILITY.respond(200, WEEK);

        var response = as("employee").document(MINE).executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(response.field("myAvailability.version").toEntity(Integer.class)).isEqualTo(3);
        assertThat(response.field("myAvailability.slots[1]").toEntity(Map.class))
                .isEqualTo(Map.of("day", "SATURDAY", "start", "00:00", "end", "24:00", "kind", "UNAVAILABLE"));
        var sent = AVAILABILITY.requests().getFirst();
        assertThat(sent.target()).isEqualTo("/v1/availability/me");
        assertThat(sent.header("Authorization")).isEqualTo("Bearer employee");
    }

    @Test
    void savesTheWeekWithIfMatchAndServiceNames() {
        AVAILABILITY.respond(200, WEEK);

        var response = as("employee").document(SET)
                .variable("slots", List.of(Map.of("day", "MONDAY", "start", "08:00", "end", "16:00", "kind", "PREFER_NOT")))
                .variable("expectedVersion", 2)
                .executeSync();

        assertThat(response.getErrors()).isEmpty();
        var sent = AVAILABILITY.requests().getFirst();
        assertThat(sent.method()).isEqualTo("PUT");
        assertThat(sent.header("If-Match")).isEqualTo("\"2\"");
        assertThat(json.readValue(sent.body(), new TypeReference<Map<String, Object>>() { })).isEqualTo(Map.of(
                "slots", List.of(Map.of("day", "monday", "start", "08:00", "end", "16:00", "kind", "prefer_not"))));
    }

    @Test
    void aStaleSaveIsNotRetriedAndReportsTheCurrentVersion() {
        AVAILABILITY.respond(412, """
                {"type":"about:blank","title":"Precondition Failed","status":412,
                 "detail":"The availability changed since it was read; it is now at version 4.",
                 "code":"STALE_VERSION","current_version":4}
                """);

        var response = as("employee").document(SET).variable("slots", List.of()).variable("expectedVersion", 3)
                .executeSync();

        assertThat(response.getErrors().getFirst().getExtensions())
                .containsEntry("classification", "BAD_REQUEST")
                .containsEntry("code", "STALE_VERSION")
                .containsEntry("currentVersion", 4);
        assertThat(AVAILABILITY.requests()).hasSize(1);
    }

    @Test
    void invalidSlotsKeepTheServicesFieldAndCode() {
        AVAILABILITY.respond(400, """
                {"type":"about:blank","title":"Bad Request","status":400,
                 "detail":"This slot overlaps another slot on the same day.","field":"slots[1]","code":"OVERLAPPING_SLOTS"}
                """);

        var response = as("employee").document(SET).variable("slots", List.of()).executeSync();

        assertThat(response.getErrors().getFirst().getExtensions())
                .containsEntry("field", "slots[1]")
                .containsEntry("code", "OVERLAPPING_SLOTS");
    }

    @Test
    void onlyManagersReadOthersAndFailuresNameTheService() {
        var employee = as("employee").document("{ employeeAvailability(employeeId: \"e-2\") { version } }").executeSync();
        assertThat(employee.getErrors().getFirst().getExtensions()).containsEntry("classification", "FORBIDDEN");
        assertThat(AVAILABILITY.requests()).isEmpty();

        var manager = as("manager").document("{ employeeAvailability(employeeId: \"e-2\") { version } }").executeSync();
        assertThat(manager.getErrors().getFirst().getExtensions()).containsEntry("classification", "INTERNAL_ERROR");
        assertThat(manager.getErrors().getFirst().getMessage()).contains("availability service is unavailable");
        assertThat(AVAILABILITY.requests()).hasSize(3);
        assertThat(AVAILABILITY.requests().getFirst().target()).isEqualTo("/v1/availability/employees/e-2");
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
