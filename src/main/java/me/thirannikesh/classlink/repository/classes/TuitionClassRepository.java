package me.thirannikesh.classlink.repository.classes;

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
}
