package me.thirannikesh.classlink.service.fee;

public interface FeeReminderService {

	/**
	 * Tells parents about late fees in every institute: the day after the due date, then every 7 days, at most three
	 * times for each fee. One message covers all late fees of a student. Safe to run again.
	 */
	void remindParents();
}
