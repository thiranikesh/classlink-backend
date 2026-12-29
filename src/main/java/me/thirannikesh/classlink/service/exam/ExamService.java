package me.thirannikesh.classlink.service.exam;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.exam.ExamRequest;
import me.thirannikesh.classlink.dto.request.exam.MarkCorrectionRequest;
import me.thirannikesh.classlink.dto.request.exam.MarksRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamMarksResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.security.CurrentUser;

/** Exams as staff see them. Teachers reach only those of their own classes. */
public interface ExamService {

	PageResponse<ExamResponse> findByClass(CurrentUser user, long classId, Pageable pageable);

	ExamMarksResponse get(CurrentUser user, long id);

	ExamResponse create(CurrentUser user, long classId, ExamRequest request);

	/** Only before publishing. */
	ExamResponse update(CurrentUser user, long id, ExamRequest request);

	/** Only before publishing. The marks entered so far are deleted too. */
	void delete(CurrentUser user, long id);

	ExamMarksResponse saveMarks(CurrentUser user, long id, MarksRequest request);

	/** Shows the marks to students and parents, and tells the parents by SMS. It cannot be undone. */
	ExamMarksResponse publish(CurrentUser user, long id, long version);

	/** Checks that the exam can be published, and shows the SMS, without changing anything. */
	NoticeResponse previewPublish(CurrentUser user, long id, long version, Language language);

	/** Changes a published mark, with a reason for the change history. */
	ExamMarksResponse correct(CurrentUser user, long id, long studentId, MarkCorrectionRequest request);
}
