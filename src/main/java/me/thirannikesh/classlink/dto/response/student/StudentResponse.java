package me.thirannikesh.classlink.dto.response.student;

import java.time.LocalDate;
import java.util.List;

import me.thirannikesh.classlink.entity.student.Gender;
import me.thirannikesh.classlink.entity.student.StudentStatus;

public record StudentResponse(long id, long version, String studentNo, String fullName, LocalDate dateOfBirth,
		Gender gender, String school, int grade, String address, String mobile, StudentStatus status,
		boolean passwordSet, String cardNumber, List<StudentParentResponse> parents, List<StudentClassResponse> classes) {
}
