package me.thirannikesh.classlink.repository.attendance;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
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
}
