package me.thirannikesh.classlink.service.classes;

import java.time.LocalDate;
import java.util.List;

import me.thirannikesh.classlink.dto.request.classes.SessionCancelRequest;
import me.thirannikesh.classlink.dto.request.classes.SessionMoveRequest;
import me.thirannikesh.classlink.dto.response.classes.ChildResponse;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.security.CurrentUser;

/** Single class dates: cancelling and moving them (CLS-9), and the weekly timetable (CLS-12). */
public interface SessionService {

	SessionResponse cancel(CurrentUser user, long sessionId, SessionCancelRequest request);

	SessionResponse move(CurrentUser user, long sessionId, SessionMoveRequest request);

	/** Checks the change and shows its SMS, without changing or sending anything. */
	NoticeResponse previewCancel(CurrentUser user, long sessionId, SessionCancelRequest request, Language language);

	NoticeResponse previewMove(CurrentUser user, long sessionId, SessionMoveRequest request, Language language);

	/** Seven days from the given one. The student is needed only for a parent, and must be their child. */
	List<SessionResponse> week(CurrentUser user, LocalDate from, Long studentId);

	List<ChildResponse> children(CurrentUser user);
}
