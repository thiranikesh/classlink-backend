package me.thirannikesh.classlink.entity.notification;

import lombok.Getter;
import me.thirannikesh.classlink.entity.account.Language;

/** Every kind of SMS, with its default wording. Lower priority numbers are sent first. */
@Getter
public enum SmsEventType {

	ACCOUNT_CODE(0, true, true,
			"{institute}: your code is {code}. It works for 10 minutes. Do not share it.",
			"{institute}: ඔබගේ කේතය {code}. විනාඩි 10ක් වලංගුයි. කිසිවෙකුට නොදෙන්න."),
	ACCOUNT_CREATED(1, true, true,
			"{institute}: your ClassLink account is ready. Username: {username}. Set your password at {link}",
			"{institute}: ඔබගේ ClassLink ගිණුම සූදානම්. පරිශීලක නාමය: {username}. මුරපදය සකසන්න: {link}"),
	INSTITUTE_APPROVED(1, true, true,
			"ClassLink: {institute} is approved. Set your password at {link}",
			"ClassLink: {institute} අනුමතයි. මුරපදය සකසන්න: {link}"),
	INSTITUTE_REJECTED(1, true, true,
			"ClassLink: the application for {institute} was not approved. Reason: {reason}",
			"ClassLink: {institute} අයදුම්පත අනුමත නොවීය. හේතුව: {reason}"),
	SESSION_CANCELLED(2, true, true,
			"{institute}: {class} for {student} on {date}, {time} is cancelled. Reason: {reason}",
			"{institute}: {student} ගේ {class} පන්තිය ({date}, {time}) අවලංගුයි. හේතුව: {reason}"),
	SESSION_MOVED(2, true, true,
			"{institute}: {class} for {student} on {oldDate}, {oldTime} is moved to {date}, {time}, {hall}. "
					+ "Reason: {reason}",
			"{institute}: {student} ගේ {class} පන්තිය ({oldDate}, {oldTime}) {date}, {time}, {hall} වෙත මාරු කළා. "
					+ "හේතුව: {reason}"),
	TIMETABLE_ADDED(2, true, true,
			"{institute}: {class} for {student} has a new weekly time from {date}: {day} {time}, {hall}.",
			"{institute}: {student} ගේ {class} පන්තියට {date} සිට නව සතිපතා වේලාවක්: {day} {time}, {hall}."),
	TIMETABLE_CHANGED(2, true, true,
			"{institute}: {class} for {student} changes from {date}: {day} {time}, {hall}. Before: {oldDay} {oldTime}.",
			"{institute}: {student} ගේ {class} පන්තිය {date} සිට: {day} {time}, {hall}. පෙර: {oldDay} {oldTime}."),
	TIMETABLE_ENDED(2, true, true,
			"{institute}: {class} for {student} is not held on {day} {time} from {date}.",
			"{institute}: {student} ගේ {class} පන්තිය {date} සිට {day} {time} ට නොපැවැත්වේ."),
	STUDENT_ARRIVED(3, true, false,
			"{institute}: {student} arrived for {class} at {time}.{fee}",
			"{institute}: {student} {class} පන්තියට {time} ට පැමිණියා.{fee}"),
	STUDENT_LEFT(3, true, false,
			"{institute}: {student} left {class} at {time}.",
			"{institute}: {student} {class} පන්තියෙන් {time} ට පිටත් වුණා."),
	STUDENT_ARRIVED_AFTER_ALL(3, true, false,
			"{institute}: {student} has now come to {class}, at {time}.{fee}",
			"{institute}: {student} දැන් {class} පන්තියට පැමිණ සිටී ({time}).{fee}"),
	STUDENT_ABSENT(3, true, false,
			"{institute}: {student} was absent from {class} on {date}, {time}. Call {phone} with any questions.",
			"{institute}: {student} {date}, {time} {class} පන්තියට පැමිණියේ නැත. විමසීම්: {phone}."),
	/** The student is outside, so parents must know even when the monthly limit is used up. */
	STUDENT_NOT_LET_IN(2, true, true,
			"{institute}: {student} came to {class} at {time} but was not let in. {reason} Please call {phone}.",
			"{institute}: {student} {time} ට {class} පන්තියට පැමිණි නමුත් ඇතුළු කර ගත්තේ නැත. {reason} අමතන්න: {phone}."),
	PAYMENT_LATE(5, false, false,
			"{institute}: fees of {student} are late: {amount} for {classes}. Call {phone} with any questions.",
			"{institute}: {student} ගේ ගාස්තු ප්‍රමාදයි: {classes} සඳහා {amount}. විමසීම්: {phone}."),
	MARKS_PUBLISHED(5, false, false,
			"{institute}: marks of {student} for {exam}, {class}: {result}{login}",
			"{institute}: {student} ගේ {exam} ({class}) ලකුණු: {result}{login}"),
	MARKS_CORRECTED(5, false, false,
			"{institute}: corrected marks of {student} for {exam}, {class}: {result}{login}",
			"{institute}: {student} ගේ {exam} ({class}) නිවැරදි කළ ලකුණු: {result}{login}"),
	PAYMENT_RECEIVED(5, false, false,
			"{institute}: {amount} received for {student}. Receipt {receipt}. Thank you.",
			"{institute}: {student} සඳහා {amount} ලැබුණි. රිසිට්පත් අංකය {receipt}. ස්තූතියි.");

	private final int priority;
	/** Sent at any hour (SMS-7). */
	private final boolean urgent;
	/** Sent even when the monthly limit is used up (SMS-9). */
	private final boolean ignoresLimit;
	private final String english;
	private final String sinhala;

	SmsEventType(int priority, boolean urgent, boolean ignoresLimit, String english, String sinhala) {
		this.priority = priority;
		this.urgent = urgent;
		this.ignoresLimit = ignoresLimit;
		this.english = english;
		this.sinhala = sinhala;
	}

	public String defaultText(Language language) {
		return language == Language.SI ? sinhala : english;
	}
}
