package me.thirannikesh.classlink.repository.attendance;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.attendance.Attendance;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.student.Student;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

	/** Newest first, for classes that end after this time. */
	@Query("""
			select a from Attendance a join fetch a.session s join fetch s.tuitionClass join fetch s.hall
			where a.student = :student and s.endsAt > :after
			order by a.arrivedAt desc, a.id desc""")
	List<Attendance> findRecent(Student student, LocalDateTime after);

	@Query("select a from Attendance a join fetch a.student where a.session = :session")
	List<Attendance> findBySession(ClassSession session);

	Optional<Attendance> findBySessionAndStudentId(ClassSession session, long studentId);

	/** The last classes that the student attended or missed, newest first. Excused and cancelled ones do not count. */
	@Query("""
			select a from Attendance a join fetch a.session s
			where a.student = :student and s.status <> me.thirannikesh.classlink.entity.classes.SessionStatus.CANCELLED
			and a.status in (me.thirannikesh.classlink.entity.attendance.AttendanceStatus.PRESENT,
				me.thirannikesh.classlink.entity.attendance.AttendanceStatus.LATE,
				me.thirannikesh.classlink.entity.attendance.AttendanceStatus.ABSENT)
			and (:exceptSessionId is null or s.id <> :exceptSessionId)
			order by s.startsAt desc, s.id desc""")
	List<Attendance> findLastCounted(Student student, Long exceptSessionId, Limit limit);

	/** For a class that moves to a later time, to which a student who was sent away can still come. */
	@Modifying(flushAutomatically = true)
	@Query("""
			delete from Attendance a where a.session = :session
			and a.status = me.thirannikesh.classlink.entity.attendance.AttendanceStatus.NOT_LET_IN""")
	void deleteNotLetIn(ClassSession session);
}
