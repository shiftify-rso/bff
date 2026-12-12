package org.shiftify.bff.employee;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.staff.NewStaffEmployee;

import java.util.List;

public record CreateEmployeeInput(
        String name,
        String email,
        Role role,
        Seniority seniority,
        double contractHoursPerWeek,
        @Nullable List<String> departmentIds,
        @Nullable List<String> skillIds,
        @Nullable String idempotencyKey) {

    NewStaffEmployee toStaff() {
        return new NewStaffEmployee(name, email, role.toStaff(), seniority.toStaff(), contractHoursPerWeek,
                departmentIds == null ? List.of() : departmentIds,
                skillIds == null ? List.of() : skillIds);
    }
}
