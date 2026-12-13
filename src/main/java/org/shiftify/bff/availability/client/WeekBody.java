package org.shiftify.bff.availability.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** availability's representation of a week (its contracts/openapi.yaml). */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record WeekBody(String employeeId, int version, @Nullable String updatedAt, List<SlotBody> slots) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SlotBody(String day, String start, String end, String kind) {
    }
}
