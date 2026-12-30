package me.thirannikesh.classlink.entity.attendance;

/** A student without a record has not arrived yet. */
public enum AttendanceStatus {
	PRESENT,
	LATE,
	ABSENT,
	/** Does not count as an absence (ATT-9). */
	EXCUSED,
	/** Came to the door while locked (ATT-16). Does not count as an absence. */
	NOT_LET_IN
}
