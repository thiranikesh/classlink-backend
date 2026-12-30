package me.thirannikesh.classlink.repository.classes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.AbsenceCheck;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

	boolean existsBySlot(TimetableSlot slot);

	@Query("select s from ClassSession s where s.tuitionClass.id = :classId and s.endsAt >= :now")
	Page<ClassSession> findUpcoming(long classId, LocalDateTime now, Pageable pageable);

	@Query("select s.plannedDate from ClassSession s where s.slot.id = :slotId and s.plannedDate >= :from")
	Set<LocalDate> findPlannedDates(long slotId, LocalDate from);

	List<ClassSession> findBySlotAndPlannedDateGreaterThanEqual(TimetableSlot slot, LocalDate from);

	/** Classes that keep a hall or a teacher busy in this period. The caller compares the exact times (CLS-4). */
	@Query("""
			select s from ClassSession s
			where s.status in :statuses and s.startsAt >= :from and s.startsAt < :before
			and (s.hall.id = :hallId or s.tuitionClass.teacher.id = :teacherId)
			order by s.startsAt, s.id""")
	List<ClassSession> findBusy(Set<SessionStatus> statuses, Long hallId, Long teacherId, LocalDateTime from,
			LocalDateTime before);

	/** Classes that the class has moved to a time still ahead. */
	@Query("""
			select s from ClassSession s
			where s.tuitionClass.id = :classId and s.startsAt > :now
			and s.status = me.thirannikesh.classlink.entity.classes.SessionStatus.MOVED""")
	List<ClassSession> findMoved(long classId, LocalDateTime now);

	/** A moved class is found by its new time and by its original time, so both can be shown (CLS-12). */
	@Query("""
			select s from ClassSession s join fetch s.tuitionClass c join fetch c.teacher join fetch s.hall
				left join fetch s.originalHall
			where c.teacher.id = :teacherId
			and ((s.startsAt >= :from and s.startsAt < :before)
				or (s.originalStartsAt >= :from and s.originalStartsAt < :before))
			order by s.startsAt, s.id""")
	List<ClassSession> findForTeacher(long teacherId, LocalDateTime from, LocalDateTime before);

	/** Only classes on days when the student was enrolled. */
	@Query("""
			select s from ClassSession s join fetch s.tuitionClass c join fetch c.teacher join fetch s.hall
				left join fetch s.originalHall
			where ((s.startsAt >= :from and s.startsAt < :before)
				or (s.originalStartsAt >= :from and s.originalStartsAt < :before))
			and exists (select e.id from Enrolment e
				where e.student.id = :studentId and e.tuitionClass = c
				and (e.startDate <= s.plannedDate or e.startDate <= cast(s.startsAt as LocalDate))
				and (e.endDate is null or (e.endDate > e.startDate
					and (e.endDate > s.plannedDate or e.endDate > cast(s.startsAt as LocalDate)))))
			order by s.startsAt, s.id""")
	List<ClassSession> findForStudent(long studentId, LocalDateTime from, LocalDateTime before);

	@Query("""
			select count(a) > 0 from Attendance a
			where a.arrivedAt is not null and a.session.slot.id = :slotId and a.session.plannedDate = :day
			and a.session.status = me.thirannikesh.classlink.entity.classes.SessionStatus.SCHEDULED""")
	boolean hasArrivals(long slotId, LocalDate day);

	/**
	 * Cancelled and moved classes stay, because people were already told about them. So do those with arrivals. The
	 * database removes excuses for the others.
	 */
	@Modifying(flushAutomatically = true)
	@Query("""
			delete from ClassSession s where s.slot.id = :slotId and s.plannedDate >= :from
			and s.status = me.thirannikesh.classlink.entity.classes.SessionStatus.SCHEDULED
			and not exists (select a.id from Attendance a where a.session = s and a.arrivedAt is not null)""")
	void deletePlannedFrom(long slotId, LocalDate from);

	/** For a class that closes. */
	@Modifying(flushAutomatically = true)
	@Query("""
			delete from ClassSession s where s.tuitionClass.id = :classId and s.startsAt > :now
			and s.status <> me.thirannikesh.classlink.entity.classes.SessionStatus.CANCELLED
			and not exists (select a.id from Attendance a where a.session = s and a.arrivedAt is not null)""")
	void deleteUpcoming(long classId, LocalDateTime now);

	/** Classes whose absences were not marked yet. */
	@Query("""
			select s.id from ClassSession s
			where s.absenceCheck is null and s.startsAt > :after and s.startsAt <= :until
			and s.status <> me.thirannikesh.classlink.entity.classes.SessionStatus.CANCELLED
			order by s.startsAt, s.id""")
	List<Long> findToCheck(LocalDateTime after, LocalDateTime until);

	/** Leaves the version alone, so that a cancellation someone is typing still works. */
	@Modifying(flushAutomatically = true)
	@Query("update ClassSession s set s.absenceCheck = :result where s.id = :sessionId")
	void saveAbsenceCheck(long sessionId, AbsenceCheck result);

	/** A student marked after the check shows that attendance is being taken. */
	@Query("""
			select s from ClassSession s join fetch s.tuitionClass
			where s.absenceCheck = me.thirannikesh.classlink.entity.classes.AbsenceCheck.NOBODY_CAME
			and s.startsAt > :after
			and s.status <> me.thirannikesh.classlink.entity.classes.SessionStatus.CANCELLED
			and not exists (select a.id from Attendance a where a.session = s and a.arrivedAt is not null)
			order by s.startsAt, s.id""")
	List<ClassSession> findUnmarked(LocalDateTime after);
}
