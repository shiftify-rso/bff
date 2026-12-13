package org.shiftify.bff.availability;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.availability.client.AvailabilityClient;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;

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

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'employee')")
    public WeeklyAvailability setMyAvailability(@AuthenticationPrincipal Jwt jwt,
                                                @Argument List<AvailabilitySlot> slots,
                                                @Argument @Nullable Integer expectedVersion) {
        var body = slots.stream().map(AvailabilitySlot::toService).toList();
        return WeeklyAvailability.from(availability.replaceMine(jwt.getTokenValue(), body, expectedVersion));
    }
}
