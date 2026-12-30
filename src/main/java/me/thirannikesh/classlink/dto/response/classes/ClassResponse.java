package me.thirannikesh.classlink.dto.response.classes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.Medium;

/** Enrolled counts the seats taken, including students who start later. */
public record ClassResponse(long id, long version, String name, String subject, int grade, Medium medium, long teacherId,
		String teacherName, BigDecimal monthlyFee, int capacity, long enrolled, LocalDate startDate, ClassStatus status,
		List<SlotResponse> slots) {
}
