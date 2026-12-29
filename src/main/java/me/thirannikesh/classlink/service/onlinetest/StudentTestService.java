package me.thirannikesh.classlink.service.onlinetest;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.StudentTestResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestPaperResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestReviewResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Taking a test. Every method works for the logged-in student only. */
public interface StudentTestService {

	PageResponse<StudentTestResponse> find(CurrentUser user, Pageable pageable);

	/** Starts the test, or continues it after the page was closed. The time keeps running meanwhile. */
	TestPaperResponse start(CurrentUser user, long testId);

	void answer(CurrentUser user, long testId, long questionId, int choice);

	/** Safe to repeat. */
	void submit(CurrentUser user, long testId);

	TestReviewResponse review(CurrentUser user, long testId);
}
