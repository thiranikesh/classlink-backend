package me.thirannikesh.classlink.dto.response.classes;

import java.time.LocalDate;
import java.time.LocalTime;

import me.thirannikesh.classlink.entity.classes.TimetableSlot;

public record SlotResponse(long id, int dayOfWeek, LocalTime startTime, LocalTime endTime, long hallId, String hallName,
		int hallCapacity, LocalDate validFrom, LocalDate validTo) {

	public static SlotResponse of(TimetableSlot slot) {
		return new SlotResponse(slot.getId(), slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime(),
				slot.getHall().getId(), slot.getHall().getName(), slot.getHall().getCapacity(), slot.getValidFrom(),
				slot.getValidTo());
	}
}
