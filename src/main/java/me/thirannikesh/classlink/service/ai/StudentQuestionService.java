package me.thirannikesh.classlink.service.ai;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.ai.AskRequest;
import me.thirannikesh.classlink.dto.request.ai.CorrectionRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.ai.AllowanceResponse;
import me.thirannikesh.classlink.dto.response.ai.ClassQuestionResponse;
import me.thirannikesh.classlink.dto.response.ai.OwnQuestionResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Students ask the AI about the subject of a class, and its teacher sees and corrects the answers. */
public interface StudentQuestionService {

	AllowanceResponse allowance(CurrentUser user);

	PageResponse<OwnQuestionResponse> findOwn(CurrentUser user, long classId, Pageable pageable);

	OwnQuestionResponse ask(CurrentUser user, AskRequest request);

	/** The student thinks the answer is wrong. */
	OwnQuestionResponse report(CurrentUser user, long id);

	/** Give a student to see only their questions. */
	PageResponse<ClassQuestionResponse> findByClass(CurrentUser user, long classId, Long studentId, Pageable pageable);

	ClassQuestionResponse correct(CurrentUser user, long id, CorrectionRequest request);
}
