package org.shiftify.bff.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record StaffEmployeePage(List<Item> items, boolean hasMore) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(String cursor, StaffEmployee employee) {
    }
}
