package me.thirannikesh.classlink.dto.request.attendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why a student is excused, or let in while locked. */
public record AttendanceReasonRequest(@NotBlank @Size(max = 300) String reason) {
}
