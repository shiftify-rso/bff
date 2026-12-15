package org.shiftify.bff.schedule.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

/** schedule's representations (its contracts/openapi.yaml). */
public final class ScheduleBodies {
    private ScheduleBodies() {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScheduleBody(String id, List<String> departmentIds, String periodStart, String periodEnd,
                               String status, int version, @Nullable String publishedAt, ValidationBody validation) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ValidationBody(String status, boolean canPublish, List<ViolationBody> violations,
                                 @Nullable String validatedAt) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ViolationBody(String ruleId, String ruleType, boolean hard, String employeeId, String shiftId,
                                String message) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShiftBody(String id, String scheduleId, String startsAt, String endsAt, @Nullable String departmentId,
                            List<SlotBody> slots) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SlotBody(String positionId, int count) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AssignmentBody(String id, String scheduleId, String shiftId, String positionId, String employeeId,
                                 boolean locked) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShiftChangeBody(ShiftBody shift, int version, ValidationBody validation) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AssignmentChangeBody(AssignmentBody assignment, int version, ValidationBody validation) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record NewSchedule(String periodStart, String periodEnd, List<String> departmentIds) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record NewShift(String startsAt, String endsAt, @Nullable String departmentId, List<SlotBody> slots) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record NewAssignment(String positionId, String employeeId) {
    }
}
