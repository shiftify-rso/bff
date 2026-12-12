package org.shiftify.bff.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
record StaffProblem(String detail, String field, String code) {
}
