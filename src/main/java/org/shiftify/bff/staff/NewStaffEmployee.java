package org.shiftify.bff.staff;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record NewStaffEmployee(
        String name,
        String email,
        String role,
        String seniority,
        double contractHoursPerWeek,
        List<String> departmentIds,
        List<String> skillIds) {
}
