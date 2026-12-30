package me.thirannikesh.classlink.repository.student;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentStatus;

public interface StudentRepository extends JpaRepository<Student, Long> {

	boolean existsByFullNameAndDateOfBirth(String fullName, LocalDate dateOfBirth);

	/** The mobile is part of a number without its first 0, and matches parents as well (STU-10). */
	@Query("""
			select s from Student s
			where (:status is null or s.status = :status)
			and (:grade is null or s.grade = :grade)
			and (:classId is null or exists (select e.id from Enrolment e
				where e.student = s and e.tuitionClass.id = :classId and (e.endDate is null
					or (e.endDate > :day and e.endDate > e.startDate))))
			and (:search is null or s.fullName like concat('%', :search, '%')
				or s.studentNo like concat('%', :search, '%')
				or (:mobile is not null and (s.mobile like concat('%', :mobile, '%')
					or exists (select l.id from StudentParent l
						where l.student = s and l.parent.mobile like concat('%', :mobile, '%')))))""")
	Page<Student> search(StudentStatus status, Integer grade, Long classId, LocalDate day, String search, String mobile,
			Pageable pageable);

	@Query("""
			select count(l) > 0 from StudentParent l
			where l.parent = :parent
			and l.student.status = me.thirannikesh.classlink.entity.student.StudentStatus.ACTIVE""")
	boolean hasActiveChild(Parent parent);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Student s where s.id = :id")
	Optional<Student> findLocked(Long id);

	Optional<Student> findByStudentNo(String studentNo);

	Optional<Student> findByUserId(Long userId);

	/** The active children of a parent, found by the parent's login. */
	@Query("""
			select l.student from StudentParent l
			where l.parent.user.id = :userId
			and l.student.status = me.thirannikesh.classlink.entity.student.StudentStatus.ACTIVE
			order by l.student.fullName, l.student.id""")
	List<Student> findChildren(Long userId);

	/** Students without a phone whose primary parent is this one (ACC-4). */
	@Query("""
			select l.student from StudentParent l
			where l.parent = :parent and l.primary = true and l.student.mobile is null""")
	List<Student> findReachedThrough(Parent parent);
}
