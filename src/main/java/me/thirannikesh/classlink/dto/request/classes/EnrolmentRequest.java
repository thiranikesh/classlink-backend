package me.thirannikesh.classlink.dto.request.classes;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** The start date is today when it is left out. */
public record EnrolmentRequest(@NotNull Long studentId, LocalDate startDate, Boolean allowOverlap) {
}
