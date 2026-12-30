package me.thirannikesh.classlink.entity.fee;

/** Calculated from the amount, payments, waivers and due date, never stored. */
public enum FeeStatus {
	/** Nothing is charged for this month. */
	FREE,
	PAID,
	WAIVED,
	PARTLY_PAID,
	UNPAID,
	OVERDUE
}
