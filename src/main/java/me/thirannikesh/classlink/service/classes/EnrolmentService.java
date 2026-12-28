package me.thirannikesh.classlink.service.classes;

import java.time.LocalDate;
import java.util.Collection;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.classes.EnrolmentRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.EnrolmentResponse;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;

public interface EnrolmentService {

	PageResponse<EnrolmentResponse> findByClass(long classId, boolean ended, Pageable pageable);

	EnrolmentResponse enrol(long classId, EnrolmentRequest request);

	EnrolmentResponse end(long classId, long enrolmentId, LocalDate endDate);

	/** Used during registration. Must be called inside the transaction that saves the student (STU-5). */
	void enrolNew(Student student, Collection<Long> classIds, boolean allowOverlap);

	/** Must be called inside the transaction that makes the student inactive. */
	void endAll(Student student);

	/** Must be called inside the transaction that closes the class. */
	void endAll(TuitionClass tuitionClass);
}
