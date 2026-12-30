package me.thirannikesh.classlink.repository.classes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;

/**
 * An enrolment is open on a day when it has not ended by then. Its start may still be ahead. One that was cancelled
 * before it began ends on its own first day, so it is never open.
 */
public interface EnrolmentRepository extends JpaRepository<Enrolment, Long> {

	boolean existsByTuitionClass(TuitionClass tuitionClass);

	interface SeatCount {

		Long getClassId();

		Long getSeats();
	}

	@Query("""
			select e.tuitionClass.id as classId, count(e) as seats from Enrolment e
			where e.tuitionClass.id in :classIds and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))
			group by e.tuitionClass.id""")
	List<SeatCount> countSeats(Collection<Long> classIds, LocalDate day);

	@Query("""
			select count(e) > 0 from Enrolment e
			where e.student = :student and e.tuitionClass = :tuitionClass
			and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))""")
	boolean isEnrolled(Student student, TuitionClass tuitionClass, LocalDate day);

	/** The student is found by their login. Unlike an open enrolment, this one must have begun. */
	@Query("""
			select count(e) > 0 from Enrolment e
			where e.student.user.id = :userId and e.tuitionClass = :tuitionClass and e.startDate <= :day
			and (e.endDate is null or e.endDate > :day)""")
	boolean attends(Long userId, TuitionClass tuitionClass, LocalDate day);

	@Query("select e from Enrolment e where e.student = :student and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))")
	List<Enrolment> findOpen(Student student, LocalDate day);

	@Query("select e from Enrolment e where e.tuitionClass = :tuitionClass and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))")
	List<Enrolment> findOpen(TuitionClass tuitionClass, LocalDate day);

	/** The open enrolments of several students at once. */
	@Query("""
			select e from Enrolment e join fetch e.tuitionClass c
			where e.student.id in :studentIds and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))
			order by c.name, e.id""")
	List<Enrolment> findOpen(Collection<Long> studentIds, LocalDate day);

	/** A student who is or was in the class on that day. */
	@Query("""
			select st from Student st
			where st.id = :studentId and exists (select e.id from Enrolment e
				where e.student = st and e.tuitionClass.id = :classId and e.startDate <= :day
				and (e.endDate is null or e.endDate > e.startDate))""")
	Optional<Student> findStudentOf(Long classId, Long studentId, LocalDate day);

	/** Students enrolled on any of these days. */
	@Query("""
			select st from Student st
			where exists (select e.id from Enrolment e
				where e.student = st and e.tuitionClass = :tuitionClass and e.startDate <= :last
				and (e.endDate is null or (e.endDate > :first and e.endDate > e.startDate)))
			order by st.id""")
	List<Student> findStudents(TuitionClass tuitionClass, LocalDate first, LocalDate last);

	/** Active students who were already enrolled when a class of this day began. */
	@Query("""
			select st from Student st
			where st.status = me.thirannikesh.classlink.entity.student.StudentStatus.ACTIVE
			and exists (select e.id from Enrolment e
				where e.student = st and e.tuitionClass = :tuitionClass and e.startDate <= :day and e.createdAt <= :began
				and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate)))
			order by st.id""")
	List<Student> findExpected(TuitionClass tuitionClass, LocalDate day, Instant began);

	@Query(value = """
			select e from Enrolment e join fetch e.student
			where e.tuitionClass.id = :classId and ((:ended = true and (e.endDate <= :day or e.endDate = e.startDate))
				or (:ended = false and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))))""",
			countQuery = """
			select count(e) from Enrolment e
			where e.tuitionClass.id = :classId and ((:ended = true and (e.endDate <= :day or e.endDate = e.startDate))
				or (:ended = false and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate))))""")
	Page<Enrolment> findByClass(long classId, boolean ended, LocalDate day, Pageable pageable);
}
