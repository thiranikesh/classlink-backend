package me.thirannikesh.classlink.repository.classes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.ClassSession;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

	@Query("select s from ClassSession s where s.tuitionClass.id = :classId and s.endsAt >= :now")
	Page<ClassSession> findUpcoming(long classId, LocalDateTime now, Pageable pageable);

	@Query("select s.plannedDate from ClassSession s where s.slot.id = :slotId and s.plannedDate >= :from")
	Set<LocalDate> findPlannedDates(long slotId, LocalDate from);

	@Modifying(flushAutomatically = true)
	@Query("delete from ClassSession s where s.slot.id = :slotId and s.plannedDate >= :from")
	void deletePlannedFrom(long slotId, LocalDate from);
}
