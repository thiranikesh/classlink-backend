package me.thirannikesh.classlink.service.impl.classes;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.exception.ConflictException;

/** Names the class that already uses a hall or a teacher (CLS-4). */
final class SessionClashes {

	private SessionClashes() {
	}

	/** The found classes share the hall or the teacher with this one. Refuses the first that overlaps. */
	static void refuse(List<ClassSession> found, ClassSession session, LocalDateTime startsAt, LocalDateTime endsAt,
			Hall hall) {
		for (ClassSession other : found) {
			if (!Objects.equals(other.getId(), session.getId()) && other.getStartsAt().isBefore(endsAt)
					&& other.getEndsAt().isAfter(startsAt)) {
				Map<String, Object> details = describe(other.getTuitionClass().getName(), other.getHall().getName(),
						other.getStartsAt().getDayOfWeek().getValue(), other.getStartsAt().toLocalTime(),
						other.getEndsAt().toLocalTime());
				throw Objects.equals(other.getHall().getId(), hall.getId()) ? hallBusy(details) : teacherBusy(details);
			}
		}
	}

	static ConflictException hallBusy(Map<String, Object> details) {
		return new ConflictException("HALL_BUSY", "Another class uses this hall at this time", details);
	}

	static ConflictException teacherBusy(Map<String, Object> details) {
		return new ConflictException("TEACHER_BUSY", "The teacher has another class at this time", details);
	}

	static Map<String, Object> describe(TimetableSlot slot) {
		return describe(slot.getTuitionClass().getName(), slot.getHall().getName(), slot.getDayOfWeek(),
				slot.getStartTime(), slot.getEndTime());
	}

	/** Lets the frontend name the clash in the user's language. */
	private static Map<String, Object> describe(String className, String hall, int day, LocalTime start,
			LocalTime end) {
		return Map.of("className", className, "hall", hall, "day", day, "start", start.toString(), "end",
				end.toString());
	}
}
