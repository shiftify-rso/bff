package org.shiftify.bff.availability;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.availability.client.AvailabilityClient;
import org.shiftify.bff.availability.client.WeekBody;
import org.shiftify.bff.employee.Employee;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Controller
public class AvailabilityController {
    private final AvailabilityClient availability;

    AvailabilityController(AvailabilityClient availability) {
        this.availability = availability;
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'employee')")
    public WeeklyAvailability myAvailability(@AuthenticationPrincipal Jwt jwt) {
        return WeeklyAvailability.from(availability.mine(jwt.getTokenValue()));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public WeeklyAvailability employeeAvailability(@AuthenticationPrincipal Jwt jwt, @Argument String employeeId) {
        return WeeklyAvailability.from(availability.ofEmployee(jwt.getTokenValue(), employeeId));
    }

    /** Every employee in the response at once (e.g. a page of employees), with one call to availability. */
    @BatchMapping(typeName = "Employee", field = "availability")
    public Map<Employee, WeeklyAvailability> availability(List<Employee> employees, Principal principal) {
        var ids = employees.stream().map(Employee::id).distinct().toList();
        var weeks = availability.ofEmployees(accessToken(principal), ids).stream()
                .collect(Collectors.toMap(WeekBody::employeeId, Function.identity(), (first, second) -> first));
        var result = new HashMap<Employee, WeeklyAvailability>();
        for (var employee : employees) {
            var week = weeks.get(employee.id());
            if (week != null) {
                result.put(employee, WeeklyAvailability.from(week));
            }
        }
        return result;
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'employee')")
    public WeeklyAvailability setMyAvailability(@AuthenticationPrincipal Jwt jwt,
                                                @Argument List<AvailabilitySlot> slots,
                                                @Argument @Nullable Integer expectedVersion) {
        var body = slots.stream().map(AvailabilitySlot::toService).toList();
        return WeeklyAvailability.from(availability.replaceMine(jwt.getTokenValue(), body, expectedVersion));
    }

    private static String accessToken(Principal principal) {
        if (principal instanceof JwtAuthenticationToken token) {
            return token.getToken().getTokenValue();
        }
        throw new AccessDeniedException("A bearer token is required.");
    }
}
