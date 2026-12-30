package me.thirannikesh.classlink.service.attendance;

import me.thirannikesh.classlink.dto.request.attendance.TapRequest;
import me.thirannikesh.classlink.dto.response.attendance.AttendanceResponse;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse;
import me.thirannikesh.classlink.security.CurrentUser;

public interface AttendanceService {

	/** Marks the arrival or leaving of a student, and queues the SMS to the parents. */
	TapResponse tap(CurrentUser user, TapRequest request);

	/** Lets a locked student in for today, and clears the absences before it (ATT-18). */
	void letIn(CurrentUser user, long studentId, String reason);

	/** Teachers reach only their own classes. */
	AttendanceResponse list(CurrentUser user, long sessionId);
}
