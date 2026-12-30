package me.thirannikesh.classlink.entity.classes;

public enum SessionStatus {
	SCHEDULED,
	/** Held at another date, time or hall than the timetable says. */
	MOVED,
	CANCELLED
}
