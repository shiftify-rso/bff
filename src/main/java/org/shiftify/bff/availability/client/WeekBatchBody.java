package org.shiftify.bff.availability.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** availability's answer to {@code GET /v1/availability/employees?ids=…}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WeekBatchBody(List<WeekBody> employees) {
}
