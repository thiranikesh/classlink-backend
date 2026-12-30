package me.thirannikesh.classlink.service.onlinetest;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.onlinetest.TestClosingRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestDetailsResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Tests as the teacher writes them. Owners and the office may only look. */
public interface OnlineTestService {

	PageResponse<TestResponse> findByClass(CurrentUser user, long classId, Pageable pageable);

	TestDetailsResponse get(CurrentUser user, long id);

	TestDetailsResponse create(CurrentUser user, long classId, TestRequest request);

	/** Replaces the details and all questions, as long as nobody has started. */
	TestDetailsResponse update(CurrentUser user, long id, TestRequest request);

	/** Refused once a student has started. */
	void delete(CurrentUser user, long id);

	/** Gives the test to the class. */
	TestDetailsResponse open(CurrentUser user, long id, long version);

	/** Takes the test back, as long as nobody has started. */
	TestDetailsResponse takeBack(CurrentUser user, long id, long version);

	/** The only thing that can change after students have started. */
	TestDetailsResponse changeClosing(CurrentUser user, long id, TestClosingRequest request);
}
