package me.thirannikesh.classlink.service.classes;

import java.time.LocalDate;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.classes.SlotRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.classes.TuitionClass;

/** Weekly times, and the class dates created from them. */
public interface TimetableService {

	void addSlot(long classId, SlotRequest request);

	/** Applies from the given date. Earlier dates keep the old time and hall. */
	void changeSlot(long classId, long slotId, SlotRequest request);

	/** The given date is the first one without this class. */
	void endSlot(long classId, long slotId, LocalDate from);

	PageResponse<SessionResponse> upcoming(long classId, Pageable pageable);

	/** Creates missing dates to the end of next month, for every active institute (CLS-6). Safe to repeat. */
	void createMissingSessions();

	/** The same for the current institute. Must be called inside a transaction that has locked it. */
	void createMissingForInstitute();

	/** Must be called inside the transaction that closes the class. */
	void endAll(TuitionClass tuitionClass);

	/** Refuses a teacher who already teaches at one of the class's times (CLS-4). */
	void requireFree(UserAccount teacher, TuitionClass tuitionClass);
}
