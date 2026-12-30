package me.thirannikesh.classlink.dto.response.attendance;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;
import me.thirannikesh.classlink.entity.fee.FeeStatus;

/**
 * Times are local. The fee is the one of this month for this class, and overdue is what is late in total (ATT-5). The
 * choices are the classes to choose from, or those that a student who left one can stay for.
 */
public record TapResponse(TapResult result, Long studentId, String studentNo, String studentName, SessionInfo session,
		AttendanceStatus status, LocalDateTime arrivedAt, LocalDateTime leftAt, Fee fee, BigDecimal overdue,
		boolean parentsTold, Lock lock, List<SessionInfo> choices) {

	public record SessionInfo(long id, String className, String hallName, LocalDateTime startsAt,
			LocalDateTime endsAt) {
	}

	/** Why the student is kept out. A reason that does not apply is null. */
	public record Lock(BigDecimal overdue, Integer absences) {
	}

	public record Fee(YearMonth month, FeeStatus status, BigDecimal balance) {
	}
}
