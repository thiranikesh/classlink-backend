package me.thirannikesh.classlink.dto.response.attendance;

/** What the door page tells the person at the door (ATT-3). */
public enum TapResult {
	ARRIVED,
	LEFT,
	/** Locked for late fees or absences, so the arrival was not marked. */
	NOT_LET_IN,
	/** Nothing was changed. */
	ALREADY_MARKED,
	/** Several classes fit, so the operator chooses one. */
	CHOOSE,
	NO_CLASS,
	NOT_VALID
}
