package me.thirannikesh.classlink.repository.fee;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.fee.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByIdempotencyKey(String idempotencyKey);

	/** The search is part of a name or student ID, or a receipt number. */
	@Query(value = """
			select p from Payment p join fetch p.student s join fetch p.receivedBy
			where (:studentId is null or s.id = :studentId)
			and (:search is null or s.fullName like concat('%', :search, '%')
				or s.studentNo like concat('%', :search, '%') or p.receiptNo = :receiptNo)
			order by p.id desc""", countQuery = """
			select count(p) from Payment p join p.student s
			where (:studentId is null or s.id = :studentId)
			and (:search is null or s.fullName like concat('%', :search, '%')
				or s.studentNo like concat('%', :search, '%') or p.receiptNo = :receiptNo)""")
	Page<Payment> search(Long studentId, String search, Integer receiptNo, Pageable pageable);
}
