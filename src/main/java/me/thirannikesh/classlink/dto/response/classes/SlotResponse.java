package me.thirannikesh.classlink.dto.response.classes;

import java.time.LocalDate;
import java.time.LocalTime;

public record SlotResponse(long id, int dayOfWeek, LocalTime startTime, LocalTime endTime, long hallId, String hallName,
		int hallCapacity, LocalDate validFrom, LocalDate validTo) {
}
