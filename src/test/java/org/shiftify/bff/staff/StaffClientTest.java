package org.shiftify.bff.staff;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.shiftify.bff.downstream.Downstream;
import org.shiftify.bff.downstream.DownstreamRejection;
import org.shiftify.bff.downstream.DownstreamUnavailable;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StaffClientTest {
    private static final String ANA = """
            {"id":"1c90399c-260b-47e8-90e0-b68dadfb2dcf","name":"Ana Novak","email":"ana@example.test",
             "role":"employee","seniority":"junior","contract_hours_per_week":37.5,"department_ids":[],"skill_ids":[]}
            """;

    private MockRestServiceServer server;
    private StaffClient staff;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        staff = new StaffClient(Downstream.configure(builder, "staff", URI.create("http://staff"), JsonMapper.builder().build(),
                StaffClient::inputName).build());
    }

    @Test
    void createsWithCallersTokenSnakeCaseBodyAndIdempotencyKey() {
        server.expect(requestTo("http://staff/v1/employees"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer user-token"))
                .andExpect(header("Idempotency-Key", "key-1"))
                .andExpect(content().json("""
                        {"name":"Ana Novak","email":"ana@example.test","role":"employee","seniority":"junior",
                         "contract_hours_per_week":37.5,"department_ids":[],"skill_ids":[]}
                        """, JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(ANA));

        var created = staff.createEmployee("user-token",
                new NewStaffEmployee("Ana Novak", "ana@example.test", "employee", "junior", 37.5, List.of(), List.of()),
                "key-1");

        assertThat(created.id()).isEqualTo("1c90399c-260b-47e8-90e0-b68dadfb2dcf");
        assertThat(created.contractHoursPerWeek()).isEqualTo(37.5);
        server.verify();
    }

    @Test
    void createWithoutKeySendsNoIdempotencyHeader() {
        server.expect(requestTo("http://staff/v1/employees"))
                .andExpect(headerDoesNotExist("Idempotency-Key"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(ANA));

        staff.createEmployee("t", new NewStaffEmployee("Ana Novak", "ana@example.test", "employee", "junior", 37.5,
                List.of(), List.of()), null);

        server.verify();
    }

    @Test
    void listsAPageWithLimitAndCursor() {
        server.expect(requestTo("http://staff/v1/employees?limit=2&cursor=c-1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer user-token"))
                .andRespond(withSuccess("""
                        {"items":[{"cursor":"c-2","employee":%s}],"has_more":true}
                        """.formatted(ANA), MediaType.APPLICATION_JSON));

        var page = staff.listEmployees("user-token", 2, "c-1");

        assertThat(page.hasMore()).isTrue();
        assertThat(page.items()).singleElement().satisfies(item -> {
            assertThat(item.cursor()).isEqualTo("c-2");
            assertThat(item.employee().name()).isEqualTo("Ana Novak");
        });
    }

    @Test
    void missingEmployeeIsEmpty() {
        server.expect(requestTo("http://staff/v1/employees/nope")).andRespond(withResourceNotFound());

        assertThat(staff.getEmployee("t", "nope")).isEmpty();
    }

    @Test
    void problemDetailsBecomeRejectionsWithFieldAndCode() {
        server.expect(requestTo("http://staff/v1/employees"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                        {"type":"about:blank","title":"Conflict","status":409,
                         "detail":"An employee with this email already exists in the organization.",
                         "field":"email","code":"EMAIL_TAKEN"}
                        """));

        assertThatThrownBy(() -> staff.createEmployee("t", new NewStaffEmployee("Ana Novak", "ana@example.test",
                "employee", "junior", 37.5, List.of(), List.of()), "k"))
                .isInstanceOfSatisfying(DownstreamRejection.class, rejection -> {
                    assertThat(rejection.status()).isEqualTo(409);
                    assertThat(rejection.extensions()).containsEntry("field", "email").containsEntry("code", "EMAIL_TAKEN");
                });
    }

    @Test
    void fieldNamesBecomeGraphQlInputNames() {
        assertThat(StaffClient.inputName("contract_hours_per_week")).isEqualTo("contractHoursPerWeek");
        assertThat(StaffClient.inputName("department_ids")).isEqualTo("departmentIds");
        assertThat(StaffClient.inputName("email")).isEqualTo("email");
        assertThat(StaffClient.inputName("cursor")).isEqualTo("after");
    }

    @Test
    void serverErrorsAndConnectionFailuresMeanUnavailable() {
        server.expect(requestTo("http://staff/v1/employees?limit=50")).andRespond(withServerError());
        assertThatThrownBy(() -> staff.listEmployees("t", 50, null)).isInstanceOf(DownstreamUnavailable.class);

        server.reset();
        server.expect(requestTo("http://staff/v1/employees?limit=50")).andRespond(withException(new IOException("timeout")));
        assertThatThrownBy(() -> staff.listEmployees("t", 50, null)).isInstanceOf(DownstreamUnavailable.class);
    }
}
