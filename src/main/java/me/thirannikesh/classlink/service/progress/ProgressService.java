package me.thirannikesh.classlink.service.progress;

import me.thirannikesh.classlink.dto.response.progress.ClassProgressResponse;
import me.thirannikesh.classlink.dto.response.progress.StudentProgressResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** How the students of a teacher's own classes are doing. */
public interface ProgressService {

	ClassProgressResponse ofClass(CurrentUser user, long classId);

	StudentProgressResponse ofStudent(CurrentUser user, long classId, long studentId);
}
