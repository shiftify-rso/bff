package org.shiftify.bff.employee;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.graphql.InvalidArgument;
import org.shiftify.bff.staff.StaffClient;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

@Controller
public class EmployeeController {
    private static final int MAX_PAGE_SIZE = 100;

    private final StaffClient staff;

    EmployeeController(StaffClient staff) {
        this.staff = staff;
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public EmployeeConnection employees(@AuthenticationPrincipal Jwt jwt,
                                        @Argument @Nullable Integer first, @Argument @Nullable String after) {
        int limit = first == null ? 50 : first;
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new InvalidArgument("first must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        return EmployeeConnection.from(staff.listEmployees(jwt.getTokenValue(), limit, after), after);
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public @Nullable Employee employee(@AuthenticationPrincipal Jwt jwt, @Argument String id) {
        return staff.getEmployee(jwt.getTokenValue(), id).map(Employee::from).orElse(null);
    }

    @MutationMapping
    @PreAuthorize("hasRole('admin')")
    public Employee createEmployee(@AuthenticationPrincipal Jwt jwt, @Argument CreateEmployeeInput input) {
        return Employee.from(staff.createEmployee(jwt.getTokenValue(), input.toStaff(), input.idempotencyKey()));
    }
}
