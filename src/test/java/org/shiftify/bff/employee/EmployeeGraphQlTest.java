package org.shiftify.bff.employee;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.shiftify.bff.FakeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.client.ClientGraphQlResponse;
import org.springframework.graphql.client.HttpSyncGraphQlClient;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(EmployeeGraphQlTest.TestTokens.class)
class EmployeeGraphQlTest {
    private static final FakeService STAFF = new FakeService();

    private static final String LIST = """
            query Employees($first: Int, $after: String) {
              employees(first: $first, after: $after) {
                edges { cursor node { id name role seniority contractHoursPerWeek } }
                pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
              }
            }
            """;
    private static final String CREATE = """
            mutation CreateEmployee($input: CreateEmployeeInput!) {
              createEmployee(input: $input) { id name email role seniority contractHoursPerWeek departmentIds skillIds }
            }
            """;
    private static final Map<String, Object> INPUT = Map.of(
            "name", "Mojca Novak", "email", "mojca@example.test", "role", "MANAGER", "seniority", "SENIOR",
            "contractHoursPerWeek", 37.5, "idempotencyKey", "k-1");
    private static final String MOJCA = """
            {"id":"e-1","name":"Mojca Novak","email":"mojca@example.test","role":"manager","seniority":"senior",
             "contract_hours_per_week":37.5,"department_ids":[],"skill_ids":[]}
            """;

    @LocalServerPort
    int port;
    @Autowired
    JsonMapper json;

    @DynamicPropertySource
    static void staff(DynamicPropertyRegistry properties) {
        properties.add("shiftify.staff.base-url", STAFF::url);
    }

    @BeforeEach
    void resetStaff() {
        STAFF.reset();
    }

    @Test
    void adminCreatesEmployeeThroughStaffWithOwnToken() {
        STAFF.respond(201, MOJCA);

        var response = as("admin").document(CREATE).variable("input", INPUT).executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(value(response, "createEmployee.role")).isEqualTo("MANAGER");
        assertThat(value(response, "createEmployee.contractHoursPerWeek")).isEqualTo(37.5);
        var sent = STAFF.requests().getFirst();
        assertThat(sent.method()).isEqualTo("POST");
        assertThat(sent.target()).isEqualTo("/v1/employees");
        assertThat(sent.header("Authorization")).isEqualTo("Bearer admin");
        assertThat(sent.header("Idempotency-Key")).isEqualTo("k-1");
        assertThat(json.readValue(sent.body(), new TypeReference<Map<String, Object>>() { })).isEqualTo(Map.of(
                "name", "Mojca Novak", "email", "mojca@example.test", "role", "manager", "seniority", "senior",
                "contract_hours_per_week", 37.5, "department_ids", List.of(), "skill_ids", List.of()));
    }

    @Test
    void managerListsEmployeesAsConnection() {
        STAFF.respond(200, """
                {"items":[{"cursor":"c-2","employee":%s}],"has_more":true}
                """.formatted(MOJCA));

        var response = as("manager").document(LIST).variable("first", 2).variable("after", "c-1").executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(STAFF.requests().getFirst().target()).isEqualTo("/v1/employees?limit=2&cursor=c-1");
        assertThat(value(response, "employees.edges[0].cursor")).isEqualTo("c-2");
        assertThat(value(response, "employees.edges[0].node.seniority")).isEqualTo("SENIOR");
        assertThat(value(response, "employees.pageInfo.hasNextPage")).isEqualTo(true);
        assertThat(value(response, "employees.pageInfo.hasPreviousPage")).isEqualTo(true);
        assertThat(value(response, "employees.pageInfo.endCursor")).isEqualTo("c-2");
    }

    @Test
    void employeeRoleIsForbiddenWithoutCallingStaff() {
        var response = as("employee").document(LIST).executeSync();

        assertThat(classification(response)).isEqualTo("FORBIDDEN");
        assertThat(STAFF.requests()).isEmpty();
    }

    @Test
    void managerCannotCreate() {
        var response = as("manager").document(CREATE).variable("input", INPUT).executeSync();

        assertThat(classification(response)).isEqualTo("FORBIDDEN");
        assertThat(STAFF.requests()).isEmpty();
    }

    @Test
    void staffValidationErrorKeepsFieldAndCode() {
        STAFF.respond(409, """
                {"type":"about:blank","title":"Conflict","status":409,
                 "detail":"An employee with this email already exists in the organization.",
                 "field":"email","code":"EMAIL_TAKEN"}
                """);

        var response = as("admin").document(CREATE).variable("input", INPUT).executeSync();

        assertThat(response.getErrors().getFirst().getExtensions())
                .containsEntry("classification", "BAD_REQUEST")
                .containsEntry("field", "email")
                .containsEntry("code", "EMAIL_TAKEN");
    }

    @Test
    void staffFieldNamesBecomeInputFieldNames() {
        STAFF.respond(400, """
                {"type":"about:blank","title":"Bad Request","status":400,
                 "detail":"Contract hours per week must be greater than 0 and at most 80.",
                 "field":"contract_hours_per_week","code":"HOURS_OUT_OF_RANGE"}
                """);

        var response = as("admin").document(CREATE).variable("input", INPUT).executeSync();

        assertThat(response.getErrors().getFirst().getExtensions())
                .containsEntry("field", "contractHoursPerWeek")
                .containsEntry("code", "HOURS_OUT_OF_RANGE");
    }

    @Test
    void failingStaffIsRetriedThenReportedWithoutDetails() {
        var response = as("admin").document(LIST).executeSync();

        assertThat(classification(response)).isEqualTo("INTERNAL_ERROR");
        assertThat(response.getErrors().getFirst().getMessage()).doesNotContain("500");
        assertThat(STAFF.requests()).hasSize(3);
    }

    @Test
    void pageSizeIsLimited() {
        var response = as("admin").document(LIST).variable("first", 101).executeSync();

        assertThat(classification(response)).isEqualTo("BAD_REQUEST");
        assertThat(STAFF.requests()).isEmpty();
    }

    @Test
    void missingEmployeeIsNull() {
        STAFF.respond(404, "{\"detail\":\"Not found\"}");

        var response = as("admin").document("{ employee(id: \"nope\") { id } }").executeSync();

        assertThat(response.getErrors()).isEmpty();
        assertThat(value(response, "employee")).isNull();
    }

    @Test
    void requestsWithoutTokenGet401() {
        var http = RestClient.create("http://localhost:" + port);

        assertThatThrownBy(() -> http.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON)
                .body("{\"query\":\"{ employees { edges { cursor } } }\"}")
                .retrieve().toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    private HttpSyncGraphQlClient as(String role) {
        return HttpSyncGraphQlClient.builder(RestClient.create())
                .url("http://localhost:" + port + "/graphql")
                .header("Authorization", "Bearer " + role)
                .build();
    }

    private static Object value(ClientGraphQlResponse response, String path) {
        return response.field(path).getValue();
    }

    private static Object classification(ClientGraphQlResponse response) {
        assertThat(response.getErrors()).isNotEmpty();
        return response.getErrors().getFirst().getExtensions().get("classification");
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
