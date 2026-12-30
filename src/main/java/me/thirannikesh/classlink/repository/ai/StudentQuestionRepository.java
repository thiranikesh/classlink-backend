package me.thirannikesh.classlink.repository.ai;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.ai.StudentQuestion;

public interface StudentQuestionRepository extends JpaRepository<StudentQuestion, Long> {

	@Query(value = """
			select q from StudentQuestion q join fetch q.tuitionClass
			where q.student.user.id = :userId and q.tuitionClass.id = :classId
			order by q.createdAt desc, q.id desc""", countQuery = """
			select count(q) from StudentQuestion q
			where q.student.user.id = :userId and q.tuitionClass.id = :classId""")
	Page<StudentQuestion> findOwn(Long userId, Long classId, Pageable pageable);

	@Query("select q from StudentQuestion q where q.id = :id and q.student.user.id = :userId")
	Optional<StudentQuestion> findOwnById(Long id, Long userId);

	/** Reported answers that wait for the teacher come first. Give a student to see only theirs. */
	@Query(value = """
			select q from StudentQuestion q join fetch q.student
			where q.tuitionClass.id = :classId and (:studentId is null or q.student.id = :studentId)
			order by case when q.reportedAt is not null and q.correction is null then 0 else 1 end,
			q.createdAt desc, q.id desc""",
			countQuery = """
			select count(q) from StudentQuestion q
			where q.tuitionClass.id = :classId and (:studentId is null or q.student.id = :studentId)""")
	Page<StudentQuestion> findByClass(Long classId, Long studentId, Pageable pageable);

	long countByTuitionClassIdAndStudentId(Long classId, Long studentId);
}
