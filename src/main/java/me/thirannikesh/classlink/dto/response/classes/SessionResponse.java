package me.thirannikesh.classlink.dto.response.classes;

import java.time.LocalDateTime;

import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.classes.TuitionClass;

/** Times are local times in Sri Lanka, without a zone. The original values are null unless the class was moved. */
public record SessionResponse(long id, long version, long classId, String className, String subject,
		String teacherName, int capacity, LocalDateTime startsAt, LocalDateTime endsAt, long hallId, String hallName,
		SessionStatus status, String reason, LocalDateTime originalStartsAt, LocalDateTime originalEndsAt,
		String originalHallName) {

	public static SessionResponse of(ClassSession session) {
		TuitionClass tuitionClass = session.getTuitionClass();
		return new SessionResponse(session.getId(), session.getVersion(), tuitionClass.getId(),
				tuitionClass.getName(), tuitionClass.getSubject(), tuitionClass.getTeacher().getFullName(),
				tuitionClass.getCapacity(), session.getStartsAt(), session.getEndsAt(), session.getHall().getId(),
				session.getHall().getName(), session.getStatus(), session.getChangeReason(),
				session.getOriginalStartsAt(), session.getOriginalEndsAt(),
				session.getOriginalHall() == null ? null : session.getOriginalHall().getName());
	}
}
