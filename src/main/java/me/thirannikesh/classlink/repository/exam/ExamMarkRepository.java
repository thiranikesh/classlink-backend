package me.thirannikesh.classlink.repository.exam;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.student.Student;

public interface ExamMarkRepository extends JpaRepository<ExamMark, Long> {

	@Query("select m from ExamMark m join fetch m.student where m.exam.id in :examIds")
	List<ExamMark> findByExams(Collection<Long> examIds);

	boolean existsByExamAndStudent(Exam exam, Student student);

	@Query("select count(m) > 0 from ExamMark m where m.exam.id = :examId and m.marks > :total")
	boolean existsAbove(Long examId, BigDecimal total);

	/** All published marks of a class, oldest exam first. */
	@Query("""
			select m from ExamMark m join fetch m.exam e join fetch m.student
			where e.tuitionClass.id = :classId
			and e.status = me.thirannikesh.classlink.entity.exam.ExamStatus.PUBLISHED
			order by e.examDate, e.id, m.id""")
	List<ExamMark> findPublishedByClass(Long classId);

	/** One student's published marks in a class, oldest exam first. */
	@Query("""
			select m from ExamMark m join fetch m.exam e
			where m.student.id = :studentId and e.tuitionClass.id = :classId
			and e.status = me.thirannikesh.classlink.entity.exam.ExamStatus.PUBLISHED
			order by e.examDate, e.id""")
	List<ExamMark> findPublishedOfStudent(Long classId, Long studentId);

	/** The student's published results, newest first. Give a class to see only that one. */
	@Query(value = """
			select m from ExamMark m join fetch m.exam e join fetch e.tuitionClass c
			where m.student.id = :studentId and (:classId is null or c.id = :classId)
			and e.status = me.thirannikesh.classlink.entity.exam.ExamStatus.PUBLISHED
			order by e.examDate desc, e.id desc""", countQuery = """
			select count(m) from ExamMark m
			where m.student.id = :studentId and (:classId is null or m.exam.tuitionClass.id = :classId)
			and m.exam.status = me.thirannikesh.classlink.entity.exam.ExamStatus.PUBLISHED""")
	Page<ExamMark> findPublished(Long studentId, Long classId, Pageable pageable);
}
