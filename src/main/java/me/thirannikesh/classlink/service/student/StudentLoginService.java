package me.thirannikesh.classlink.service.student;

import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;

/**
 * Keeps the logins of students and parents the same as their records.
 * Must be called inside the transaction that changes the record.
 */
public interface StudentLoginService {

	/** The language is used only for a new login, because people choose their own afterwards. */
	void saveStudentLogin(Student student, Language language);

	/** Call this after the parent's links to students are saved, because they decide whether the parent may log in. */
	void saveParentLogin(Parent parent, Language language);
}
