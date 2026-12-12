package org.shiftify.bff.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record StaffEmployee(
        String id,
        String name,
        String email,
        String role,
        String seniority,
        double contractHoursPerWeek,
        List<String> departmentIds,
        List<String> skillIds) {
}
