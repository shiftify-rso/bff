package org.shiftify.bff.employee;

import org.shiftify.bff.staff.StaffEmployee;

import java.util.List;

public record Employee(
        String id,
        String name,
        String email,
        Role role,
        Seniority seniority,
        double contractHoursPerWeek,
        List<String> departmentIds,
        List<String> skillIds) {

    static Employee from(StaffEmployee staff) {
        return new Employee(staff.id(), staff.name(), staff.email(), Role.fromStaff(staff.role()),
                Seniority.fromStaff(staff.seniority()), staff.contractHoursPerWeek(),
                orEmpty(staff.departmentIds()), orEmpty(staff.skillIds()));
    }

    private static List<String> orEmpty(List<String> ids) {
        return ids == null ? List.of() : ids;
    }
}
