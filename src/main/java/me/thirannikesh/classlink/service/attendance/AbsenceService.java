package me.thirannikesh.classlink.service.attendance;

import java.util.List;

import me.thirannikesh.classlink.dto.response.attendance.UnmarkedClassResponse;
import me.thirannikesh.classlink.security.CurrentUser;

public interface AbsenceService {

	/** Marks absences in every institute, for classes that began long enough ago (ATT-7). Safe to run again. */
	void markAbsences();

	/** Before or after the class. Parents of an excused student get no message about it (ATT-9). */
	void excuse(CurrentUser user, long sessionId, long studentId, String reason);

	void removeExcuse(CurrentUser user, long sessionId, long studentId, String reason);

	/** Classes of the last day to which nobody was marked (ATT-8). */
	List<UnmarkedClassResponse> findUnmarked();
}
