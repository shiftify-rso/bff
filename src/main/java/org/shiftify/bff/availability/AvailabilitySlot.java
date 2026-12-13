package org.shiftify.bff.availability;

import org.shiftify.bff.availability.client.WeekBody;

public record AvailabilitySlot(Weekday day, String start, String end, AvailabilityKind kind) {

    static AvailabilitySlot from(WeekBody.SlotBody slot) {
        return new AvailabilitySlot(Weekday.fromService(slot.day()), slot.start(), slot.end(),
                AvailabilityKind.fromService(slot.kind()));
    }

    WeekBody.SlotBody toService() {
        return new WeekBody.SlotBody(day.toService(), start, end, kind.toService());
    }
}
