package me.thirannikesh.classlink.entity.classes;

/** What was found when it was time to mark absences for a class. */
public enum AbsenceCheck {
	DONE,
	/** Attendance was probably not taken, so nobody was marked absent (ATT-8). */
	NOBODY_CAME
}
