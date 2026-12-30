package me.thirannikesh.classlink.repository.classes;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.TuitionClass;

public interface TuitionClassRepository extends JpaRepository<TuitionClass, Long> {

	@Query("""
			select c from TuitionClass c
			where (:status is null or c.status = :status)
			and (:grade is null or c.grade = :grade)
			and (:search is null or c.name like concat('%', :search, '%') or c.subject like concat('%', :search, '%')
				or c.teacher.fullName like concat('%', :search, '%'))""")
	Page<TuitionClass> search(ClassStatus status, Integer grade, String search, Pageable pageable);

	/** Active classes first. */
	@Query("select c from TuitionClass c where c.teacher.id = :teacherId order by c.status, c.name, c.id")
	List<TuitionClass> findByTeacher(Long teacherId);

	/** The classes a student attends on this day, found by the student's login. */
	@Query("""
			select c from TuitionClass c
			where exists (select e.id from Enrolment e
				where e.tuitionClass = c and e.student.user.id = :userId and e.startDate <= :day
				and (e.endDate is null or e.endDate > :day))
			order by c.name, c.id""")
	List<TuitionClass> findByStudent(Long userId, LocalDate day);
}
