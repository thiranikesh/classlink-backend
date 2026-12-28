package me.thirannikesh.classlink.repository.classes;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;

public interface TimetableSlotRepository extends JpaRepository<TimetableSlot, Long> {

	boolean existsByTuitionClass(TuitionClass tuitionClass);

	/** Times in use on this day or later. */
	@Query("""
			select s from TimetableSlot s
			where s.tuitionClass.id in :classIds and (s.validTo is null or s.validTo >= :day)
			order by s.dayOfWeek, s.startTime, s.validFrom""")
	List<TimetableSlot> findCurrent(Collection<Long> classIds, LocalDate day);

	@Query("select s from TimetableSlot s where s.validTo is null or s.validTo >= :day")
	List<TimetableSlot> findAllCurrent(LocalDate day);

	/**
	 * Uses of the hall on this weekday (CLS-4). Give the last possible date when no end is planned. The caller
	 * compares the times, because Hibernate shifts a time given as a query parameter to UTC.
	 */
	@Query("""
			select s from TimetableSlot s
			where s.hall.id = :hallId and s.dayOfWeek = :day
			and s.validFrom <= :to and (s.validTo is null or s.validTo >= :from)
			order by s.id""")
	List<TimetableSlot> findByHallAndDay(Long hallId, int day, LocalDate from, LocalDate to);

	/** The teacher's classes on this weekday. The caller compares the times, as above. */
	@Query("""
			select s from TimetableSlot s
			where s.tuitionClass.teacher.id = :teacherId and s.dayOfWeek = :day
			and s.validFrom <= :to and (s.validTo is null or s.validTo >= :from)
			order by s.id""")
	List<TimetableSlot> findByTeacherAndDay(Long teacherId, int day, LocalDate from, LocalDate to);

	/** Times of the student's other classes that overlap this class, from this day on (CLS-5). */
	@Query("""
			select s from TimetableSlot s, TimetableSlot n
			where n.tuitionClass = :newClass and s.tuitionClass <> n.tuitionClass
			and s.dayOfWeek = n.dayOfWeek and s.startTime < n.endTime and s.endTime > n.startTime
			and (s.validTo is null or (s.validTo >= :day and s.validTo >= n.validFrom))
			and (n.validTo is null or (n.validTo >= :day and n.validTo >= s.validFrom))
			and exists (select e.id from Enrolment e
				where e.student = :student and e.tuitionClass = s.tuitionClass
				and (e.endDate is null or (e.endDate > :day and e.endDate > e.startDate)))
			order by s.id""")
	List<TimetableSlot> findStudentClashes(Student student, TuitionClass newClass, LocalDate day, Limit limit);
}
