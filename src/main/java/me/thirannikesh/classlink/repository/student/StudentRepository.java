package me.thirannikesh.classlink.repository.student;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentStatus;

public interface StudentRepository extends JpaRepository<Student, Long> {

	boolean existsByFullNameAndDateOfBirth(String fullName, LocalDate dateOfBirth);

	/** The mobile is part of a number without its first 0, and matches parents as well (STU-10). */
	@Query("""
			select s from Student s
			where (:status is null or s.status = :status)
			and (:grade is null or s.grade = :grade)
			and (:search is null or s.fullName like concat('%', :search, '%')
				or s.studentNo like concat('%', :search, '%')
				or (:mobile is not null and (s.mobile like concat('%', :mobile, '%')
					or exists (select l.id from StudentParent l
						where l.student = s and l.parent.mobile like concat('%', :mobile, '%')))))""")
	Page<Student> search(StudentStatus status, Integer grade, String search, String mobile, Pageable pageable);
}
