package me.thirannikesh.classlink.repository.exam;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.exam.Exam;

public interface ExamRepository extends JpaRepository<Exam, Long> {

	Page<Exam> findByTuitionClassIdOrderByExamDateDescIdDesc(Long classId, Pageable pageable);

	/** Used for every change, so that two changes of the same exam wait for each other instead of blocking each other. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Exam e where e.id = :id")
	Optional<Exam> findLocked(Long id);
}
