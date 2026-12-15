package org.shiftify.bff.availability;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.shiftify.bff.FakeService;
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

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TeamAvailabilityGraphQlTest.TestTokens.class)
class TeamAvailabilityGraphQlTest {
    private static final FakeService STAFF = new FakeService();
    private static final FakeService AVAILABILITY = new FakeService();

    private static final String TEAM = """
            {
              employees(first: 50) {
                edges { node { id name availability { version slots { day start end kind } } } }
              }
            }
            """;
    private static final String PAGE = """
            {"has_more":false,"items":[
              {"cursor":"c-1","employee":{"id":"e-1","name":"Ana Novak","email":"ana@example.test","role":"employee",
                "seniority":"junior","contract_hours_per_week":40,"department_ids":[],"skill_ids":[]}},
              {"cursor":"c-2","employee":{"id":"e-2","name":"Bojan Kos","email":"bojan@example.test","role":"employee",
                "seniority":"senior","contract_hours_per_week":20,"department_ids":[],"skill_ids":[]}}]}
            """;
    private static final String WEEKS = """
            {"employees":[
              {"employee_id":"e-1","version":3,"updated_at":"2026-12-13T19:40:12Z",
               "slots":[{"day":"monday","start":"08:00","end":"16:00","kind":"prefer"}]},
              {"employee_id":"e-2","version":0,"updated_at":null,"slots":[]}]}
            """;

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry properties) {
        properties.add("shiftify.staff.base-url", STAFF::url);
        properties.add("shiftify.availability.base-url", AVAILABILITY::url);
    }

    @BeforeEach
    void reset() {
        STAFF.reset();
        AVAILABILITY.reset();
    }

    @Test
    void aPageOfEmployeesReadsAvailabilityInOneCall() {
        STAFF.respond(200, PAGE);
        AVAILABILITY.respond(200, WEEKS);

        var response = as("manager").document(TEAM).executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(response.field("employees.edges[0].node.availability.version").toEntity(Integer.class)).isEqualTo(3);
        assertThat(response.field("employees.edges[0].node.availability.slots[0]").toEntity(Map.class))
                .isEqualTo(Map.of("day", "MONDAY", "start", "08:00", "end", "16:00", "kind", "PREFER"));
        assertThat(response.field("employees.edges[1].node.availability.version").toEntity(Integer.class)).isZero();
        assertThat(AVAILABILITY.requests()).hasSize(1);
        var sent = AVAILABILITY.requests().getFirst();
        assertThat(URLDecoder.decode(sent.target(), StandardCharsets.UTF_8))
                .isEqualTo("/v1/availability/employees?ids=e-1,e-2");
        assertThat(sent.header("Authorization")).isEqualTo("Bearer manager");
    }

    @Test
    void employeesStillLoadWhenAvailabilityFails() {
        STAFF.respond(200, PAGE);

        var response = as("manager").document(TEAM).executeSync();

        assertThat(response.field("employees.edges[1].node.name").toEntity(String.class)).isEqualTo("Bojan Kos");
        Object availability = response.field("employees.edges[0].node.availability").getValue();
        assertThat(availability).isNull();
        assertThat(response.getErrors()).isNotEmpty().allSatisfy(error -> {
            assertThat(error.getPath()).endsWith("availability");
            assertThat(error.getMessage()).contains("availability service is unavailable");
        });
        assertThat(AVAILABILITY.requests()).hasSize(3);
    }

    @Test
    void notAskedForMeansNotCalled() {
        STAFF.respond(200, PAGE);

        var response = as("manager").document("{ employees { edges { node { id } } } }").executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(AVAILABILITY.requests()).isEmpty();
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
