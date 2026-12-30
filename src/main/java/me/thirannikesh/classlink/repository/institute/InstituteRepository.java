package me.thirannikesh.classlink.repository.institute;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;

public interface InstituteRepository extends JpaRepository<Institute, Long> {

	Optional<Institute> findByCode(String code);

	boolean existsByCode(String code);

	@Query("select i.id from Institute i where i.status = :status")
	List<Long> findIdsByStatus(InstituteStatus status);

	@Query("""
			select i from Institute i
			where (:status is null or i.status = :status)
			and (:search is null or i.name like concat('%', :search, '%') or i.code like concat('%', :search, '%'))""")
	Page<Institute> search(InstituteStatus status, String search, Pageable pageable);

	/**
	 * Makes changes to one institute's students and classes wait for each other. It must be the first query of the
	 * transaction, because MySQL shows a transaction the data as it was at its first ordinary read.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Institute i where i.id = :instituteId")
	Optional<Institute> lockForChange(long instituteId);

	/** Keeps the institute's row locked until the transaction ends, so two students cannot get the same number. */
	@Modifying
	@Query(value = "update institute set last_student_no = last_student_no + 1 where id = :instituteId",
			nativeQuery = true)
	void takeNextStudentNo(long instituteId);

	/** Receipt numbers have no gaps, because the number goes back when the payment fails (FEE-10). */
	@Modifying
	@Query(value = "update institute set last_receipt_no = last_receipt_no + 1 where id = :instituteId",
			nativeQuery = true)
	void takeNextReceiptNo(long instituteId);

	/** Correct only after takeNextReceiptNo in the same transaction. */
	@Query(value = "select last_receipt_no from institute where id = :instituteId", nativeQuery = true)
	int lastReceiptNo(long instituteId);

	/** Correct only after takeNextStudentNo in the same transaction. */
	@Query(value = "select last_student_no from institute where id = :instituteId", nativeQuery = true)
	int lastStudentNo(long instituteId);
}
