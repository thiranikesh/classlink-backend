package me.thirannikesh.classlink.dto.response.student;

import java.time.LocalDate;
import java.util.List;

import me.thirannikesh.classlink.dto.response.classes.SlotResponse;

/** A class the student is in or will join, with its weekly times and halls. */
public record StudentClassResponse(long enrolmentId, long classId, String className, LocalDate startDate,
		LocalDate endDate, List<SlotResponse> slots) {
}
