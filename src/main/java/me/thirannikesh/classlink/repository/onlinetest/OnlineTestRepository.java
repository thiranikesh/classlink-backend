package me.thirannikesh.classlink.repository.onlinetest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.student.Student;

public interface OnlineTestRepository extends JpaRepository<OnlineTest, Long> {

	Page<OnlineTest> findByTuitionClassIdOrderByOpensAtDescIdDesc(Long classId, Pageable pageable);

	boolean existsByExam(Exam exam);

	/** Used for every change, and when a student starts, so that questions cannot change at that moment. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from OnlineTest t where t.id = :id")
	Optional<OnlineTest> findLocked(Long id);

	/** Tests the student can still take, and those they took or missed. */
	@Query("""
			select t from OnlineTest t
			where t.status = me.thirannikesh.classlink.entity.onlinetest.TestStatus.OPENED
			and ((t.closesAt > :now and exists (select e.id from Enrolment e
					where e.student = :student and e.tuitionClass = t.tuitionClass and e.startDate <= :today
					and (e.endDate is null or e.endDate > :today)))
				or exists (select a.id from TestAttempt a where a.test = t and a.student = :student)
				or exists (select m.id from ExamMark m where m.exam = t.exam and m.student = :student))
			order by t.closesAt desc, t.id desc""")
	Page<OnlineTest> findForStudent(Student student, Instant now, LocalDate today, Pageable pageable);

	/** A test in the class, or in another class of the student with the same subject, that is open or closed after closedAfter. */
	@Query("""
			select count(t) > 0 from OnlineTest t
			where t.status = me.thirannikesh.classlink.entity.onlinetest.TestStatus.OPENED
			and t.opensAt <= :now and t.closesAt > :closedAfter
			and (t.tuitionClass = :tuitionClass or (lower(t.tuitionClass.subject) = lower(:#{#tuitionClass.subject})
				and exists (select e.id from Enrolment e where e.student = :student and e.tuitionClass = t.tuitionClass
					and e.startDate <= :today and (e.endDate is null or e.endDate > :today))))""")
	boolean isTestOpen(TuitionClass tuitionClass, Student student, Instant now, Instant closedAfter,
			LocalDate today);

	/** Deliberately not limited to one institute: it tells the marking job which institutes have work. */
	@Query(nativeQuery = true, value = """
			select distinct t.institute_id from online_test t
			join institute i on i.id = t.institute_id
			where t.status = 'OPENED' and t.exam_id is null and i.status <> 'SUSPENDED'""")
	List<Long> findInstitutesWithWork();

	@Query("""
			select t.id from OnlineTest t
			where t.status = me.thirannikesh.classlink.entity.onlinetest.TestStatus.OPENED
			and t.exam is null and t.closesAt <= :before""")
	List<Long> findToMark(Instant before);
}
