package me.thirannikesh.classlink.service.fee;

import me.thirannikesh.classlink.entity.classes.Enrolment;

/** Creates the monthly fees (FEE-1 to FEE-6). */
public interface FeeChargingService {

	/** Creates this month's missing fees for every active institute. Running it again changes nothing. */
	void chargeMissing();

	/** Charges the month in which a student joins. A later month is charged when it begins. */
	void chargeJoining(Enrolment enrolment);

	/** Removes unpaid fees of months in which the student is not in the class at all. */
	void removeAfterEnd(Enrolment enrolment);
}
