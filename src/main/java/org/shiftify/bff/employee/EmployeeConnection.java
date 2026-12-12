package org.shiftify.bff.employee;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.staff.StaffEmployeePage;

import java.util.List;

public record EmployeeConnection(List<Edge> edges, PageInfo pageInfo) {
    public record Edge(String cursor, Employee node) {
    }

    public record PageInfo(boolean hasNextPage, boolean hasPreviousPage,
                    @Nullable String startCursor, @Nullable String endCursor) {
    }

    static EmployeeConnection from(StaffEmployeePage page, @Nullable String after) {
        var edges = page.items().stream()
                .map(item -> new Edge(item.cursor(), Employee.from(item.employee())))
                .toList();
        var pageInfo = new PageInfo(page.hasMore(), after != null,
                edges.isEmpty() ? null : edges.getFirst().cursor(),
                edges.isEmpty() ? null : edges.getLast().cursor());
        return new EmployeeConnection(edges, pageInfo);
    }
}
