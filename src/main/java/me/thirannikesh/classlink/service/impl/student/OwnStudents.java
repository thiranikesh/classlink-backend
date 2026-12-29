package me.thirannikesh.classlink.service.impl.student;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;

/** Finds the student behind a login: a student's own record, or the chosen child of a parent. */
@Component
@RequiredArgsConstructor
public class OwnStudents {

	private final StudentRepository students;

	/** The student ID is used only for parents, and only when it is their child. */
	public Student find(CurrentUser user, Long studentId) {
		return all(user).filter(student -> user.role() == Role.STUDENT || Objects.equals(student.getId(), studentId))
				.findFirst().orElseThrow(
						() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
	}

	/** The student, or all children of a parent. */
	public Set<Long> findIds(CurrentUser user) {
		return all(user).map(Student::getId).collect(Collectors.toSet());
	}

	private Stream<Student> all(CurrentUser user) {
		return switch (user.role()) {
			case STUDENT -> students.findByUserId(user.id()).stream();
			case PARENT -> students.findChildren(user.id()).stream();
			default -> Stream.empty();
		};
	}
}
