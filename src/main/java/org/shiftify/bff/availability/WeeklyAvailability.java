package org.shiftify.bff.availability;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.availability.client.WeekBody;

import java.util.List;

public record WeeklyAvailability(String employeeId, int version, @Nullable String updatedAt,
                                 List<AvailabilitySlot> slots) {

    static WeeklyAvailability from(WeekBody week) {
        return new WeeklyAvailability(week.employeeId(), week.version(), week.updatedAt(),
                week.slots().stream().map(AvailabilitySlot::from).toList());
    }
}
