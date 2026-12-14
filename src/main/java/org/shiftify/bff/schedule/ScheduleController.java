package org.shiftify.bff.schedule;

import org.jspecify.annotations.Nullable;
import org.shiftify.bff.downstream.DownstreamRejection;
import org.shiftify.bff.schedule.client.ScheduleBodies;
import org.shiftify.bff.schedule.client.ScheduleClient;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;

/** Schedule drafts, shifts and assignments; schedule itself decides what an employee may see. */
@Controller
public class ScheduleController {
    private final ScheduleClient schedules;

    ScheduleController(ScheduleClient schedules) {
        this.schedules = schedules;
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'employee')")
    public List<ScheduleViews.Schedule> schedules(@AuthenticationPrincipal Jwt jwt) {
        return schedules.list(jwt.getTokenValue()).stream().map(ScheduleViews.Schedule::from).toList();
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('admin', 'manager', 'employee')")
    public ScheduleViews.@Nullable Schedule schedule(@AuthenticationPrincipal Jwt jwt, @Argument String id) {
        try {
            return ScheduleViews.Schedule.from(schedules.get(jwt.getTokenValue(), id));
        } catch (DownstreamRejection rejection) {
            if (rejection.status() == 404 || rejection.status() == 400) {
                return null;
            }
            throw rejection;
        }
    }

    @SchemaMapping(typeName = "Schedule")
    public List<ScheduleBodies.ShiftBody> shifts(ScheduleViews.Schedule schedule, @AuthenticationPrincipal Jwt jwt) {
        return schedules.shifts(jwt.getTokenValue(), schedule.id());
    }

    @SchemaMapping(typeName = "Schedule")
    public List<ScheduleBodies.AssignmentBody> assignments(ScheduleViews.Schedule schedule,
                                                           @AuthenticationPrincipal Jwt jwt) {
        return schedules.assignments(jwt.getTokenValue(), schedule.id());
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public ScheduleViews.Schedule createSchedule(@AuthenticationPrincipal Jwt jwt,
                                                 @Argument ScheduleViews.CreateScheduleInput input) {
        var departments = input.departmentIds() == null ? List.<String>of() : input.departmentIds();
        return ScheduleViews.Schedule.from(schedules.create(jwt.getTokenValue(),
                new ScheduleBodies.NewSchedule(input.periodStart(), input.periodEnd(), departments)));
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public ScheduleViews.ShiftChange addShift(@AuthenticationPrincipal Jwt jwt, @Argument String scheduleId,
                                              @Argument ScheduleViews.ShiftInput input) {
        var slots = input.slots().stream()
                .map(slot -> new ScheduleBodies.SlotBody(slot.positionId(), slot.count())).toList();
        return ScheduleViews.ShiftChange.from(schedules.addShift(jwt.getTokenValue(), scheduleId,
                new ScheduleBodies.NewShift(input.startsAt(), input.endsAt(), input.departmentId(), slots)));
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public ScheduleViews.AssignmentChange assignEmployee(@AuthenticationPrincipal Jwt jwt, @Argument String scheduleId,
                                                         @Argument String shiftId, @Argument String positionId,
                                                         @Argument String employeeId) {
        return ScheduleViews.AssignmentChange.from(schedules.assign(jwt.getTokenValue(), scheduleId, shiftId,
                new ScheduleBodies.NewAssignment(positionId, employeeId)));
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('admin', 'manager')")
    public ScheduleViews.AssignmentChange unassignEmployee(@AuthenticationPrincipal Jwt jwt,
                                                           @Argument String scheduleId,
                                                           @Argument String assignmentId) {
        return ScheduleViews.AssignmentChange.from(schedules.unassign(jwt.getTokenValue(), scheduleId, assignmentId));
    }
}
