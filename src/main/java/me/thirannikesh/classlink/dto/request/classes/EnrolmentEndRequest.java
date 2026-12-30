package me.thirannikesh.classlink.dto.request.classes;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record EnrolmentEndRequest(@NotNull LocalDate endDate) {
}
