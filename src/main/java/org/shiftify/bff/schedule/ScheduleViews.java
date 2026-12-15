package org.shiftify.bff.schedule;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.schedule.client.ScheduleBodies;

import java.util.List;
import java.util.Locale;

/** The GraphQL types of schedule (bff/contracts/schema.graphql), mapped from schedule's bodies. */
final class ScheduleViews {
    private ScheduleViews() {
    }

    enum ScheduleStatus { DRAFT, PUBLISHED }

    enum ValidationStatus { VALID, VIOLATIONS, UNAVAILABLE }

    /** {@code shifts} and {@code assignments} are fetched only when asked for (ScheduleController). */
    record Schedule(String id, List<String> departmentIds, String periodStart, String periodEnd, ScheduleStatus status,
                    int version, @Nullable String publishedAt, ScheduleValidation validation) {
        static Schedule from(ScheduleBodies.ScheduleBody body) {
            return new Schedule(body.id(), body.departmentIds(), body.periodStart(), body.periodEnd(),
                    upper(ScheduleStatus.class, body.status()), body.version(), body.publishedAt(),
                    ScheduleValidation.from(body.validation()));
        }
    }

    record ScheduleValidation(ValidationStatus status, boolean canPublish, List<ScheduleBodies.ViolationBody> violations,
                              @Nullable String validatedAt) {
        static ScheduleValidation from(ScheduleBodies.ValidationBody body) {
            return new ScheduleValidation(upper(ValidationStatus.class, body.status()), body.canPublish(),
                    body.violations(), body.validatedAt());
        }
    }

    record ShiftChange(ScheduleBodies.ShiftBody shift, int version, ScheduleValidation validation) {
        static ShiftChange from(ScheduleBodies.ShiftChangeBody body) {
            return new ShiftChange(body.shift(), body.version(), ScheduleValidation.from(body.validation()));
        }
    }

    record AssignmentChange(ScheduleBodies.AssignmentBody assignment, int version, ScheduleValidation validation) {
        static AssignmentChange from(ScheduleBodies.AssignmentChangeBody body) {
            return new AssignmentChange(body.assignment(), body.version(), ScheduleValidation.from(body.validation()));
        }
    }

    record CreateScheduleInput(String periodStart, String periodEnd, @Nullable List<String> departmentIds) {
    }

    record ShiftInput(String startsAt, String endsAt, @Nullable String departmentId, List<ShiftSlotInput> slots) {
    }

    record ShiftSlotInput(String positionId, int count) {
    }

    private static <E extends Enum<E>> E upper(Class<E> type, String value) {
        return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
    }
}
