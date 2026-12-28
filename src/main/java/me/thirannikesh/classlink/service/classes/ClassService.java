package me.thirannikesh.classlink.service.classes;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.classes.ClassRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.ClassResponse;
import me.thirannikesh.classlink.entity.classes.ClassStatus;

public interface ClassService {

	PageResponse<ClassResponse> search(ClassStatus status, Integer grade, String search, Pageable pageable);

	ClassResponse get(long id);

	ClassResponse create(ClassRequest request);

	/** Making a class inactive closes it: its timetable and enrolments end today. */
	ClassResponse update(long id, ClassRequest request);
}
