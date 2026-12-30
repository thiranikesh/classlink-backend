package me.thirannikesh.classlink.service.classes;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;

import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.notification.SmsEventType;

/** Tells the students of a class, and their parents, about a change by SMS (CLS-9 and CLS-10). */
public interface ClassNoticeService {

	/** What is said, except for the institute, class and student, which are added to every message. */
	record Notice(SmsEventType type, Function<Language, Map<String, String>> values) {
	}

	/**
	 * Queues one message for each student and number. Must be called inside the transaction that makes the change.
	 * Everyone enrolled on any day from the first to the last is told.
	 */
	void send(TuitionClass tuitionClass, LocalDate first, LocalDate last, Notice notice, String eventKey);

	/** What {@link #send} would send. The example is in the given language. */
	NoticeResponse preview(TuitionClass tuitionClass, LocalDate first, LocalDate last, Notice notice,
			Language language);
}
