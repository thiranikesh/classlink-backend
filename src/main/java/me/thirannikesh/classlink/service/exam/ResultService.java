package me.thirannikesh.classlink.service.exam;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.exam.ResultResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Published results of one student, newest first. */
public interface ResultService {

	/** For students and parents. A parent also gives the child. */
	PageResponse<ResultResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable);

	/** For staff, who see one student's results in one class. */
	PageResponse<ResultResponse> findInClass(CurrentUser user, long classId, long studentId, Pageable pageable);
}
