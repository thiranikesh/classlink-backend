package me.thirannikesh.classlink.service.student;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.student.CardRequest;
import me.thirannikesh.classlink.dto.request.student.StudentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.student.ParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentResponse;
import me.thirannikesh.classlink.entity.student.StudentStatus;

/** Students and their parents. */
public interface StudentService {

	PageResponse<StudentResponse> search(StudentStatus status, Integer grade, Long classId, String search,
			Pageable pageable);

	StudentResponse get(long id);

	StudentResponse create(StudentRequest request);

	StudentResponse update(long id, StudentUpdateRequest request);

	/** Used to link an existing parent instead of adding them twice (STU-4). */
	StudentResponse giveCard(long id, CardRequest request);

	StudentResponse removeCard(long id);

	ParentResponse findParent(String mobile);
}
