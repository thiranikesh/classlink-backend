package me.thirannikesh.classlink.service.onlinetest;

public interface TestMarkingService {

	/** Marks every test that has closed, for all institutes. Called by the scheduled job. */
	void markClosed();
}
