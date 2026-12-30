package me.thirannikesh.classlink.repository.fee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.fee.FeeRecord;
import me.thirannikesh.classlink.entity.fee.FeeStatus;
import me.thirannikesh.classlink.entity.student.Student;

public interface FeeRecordRepository extends JpaRepository<FeeRecord, Long> {

	/** Voided payments do not count. */
	String PAID = "(select coalesce(sum(i.amount), 0) from PaymentItem i where i.feeRecord = f and i.payment.voidedAt is null)";
	String WAIVED = "(select coalesce(sum(w.amount), 0) from FeeWaiver w where w.feeRecord = f)";
	String BALANCE = "(f.amount - " + PAID + " - " + WAIVED + ")";
	/** The one place that decides the status of a fee. */
	String STATUS = "(case when f.amount = 0 then 'FREE' when " + BALANCE + " <= 0 and " + PAID + " > 0 then 'PAID' when "
			+ BALANCE + " <= 0 then 'WAIVED' when f.dueDate < :today then 'OVERDUE' when " + PAID
			+ " > 0 then 'PARTLY_PAID' else 'UNPAID' end)";
	/** The student and class are selected too, so that they are loaded in the same query. */
	String ROW = "select f as fee, " + PAID + " as paid, " + WAIVED + " as waived, " + STATUS + " as status, "
			+ "e as enrolment, s as student, c as tuitionClass ";
	String FROM = "from FeeRecord f join f.enrolment e join e.student s join e.tuitionClass c ";
	String FILTER = """
			where (:month is null or f.feeMonth = :month) and (:classId is null or c.id = :classId)
			and (:studentId is null or s.id = :studentId)
			and (:search is null or s.fullName like concat('%', :search, '%') or s.studentNo like concat('%', :search, '%'))
			and (:toPay = false or """ + " " + BALANCE + " > 0) and (:status is null or " + STATUS + " = :status) ";

	interface FeeRow {

		FeeRecord getFee();

		BigDecimal getPaid();

		BigDecimal getWaived();

		FeeStatus getStatus();
	}

	/** Give the status as text, or null for every status. With toPay, only fees with a balance are found. */
	@Query(value = ROW + FROM + FILTER + "order by f.feeMonth desc, s.fullName, s.id, c.name, f.id",
			countQuery = "select count(f) " + FROM + FILTER)
	Page<FeeRow> search(LocalDate month, Long classId, Long studentId, String search, boolean toPay, String status,
			LocalDate today, Pageable pageable);

	@Query(ROW + FROM + "where f.id in :ids order by f.feeMonth, c.name, f.id")
	List<FeeRow> findRows(Collection<Long> ids, LocalDate today);

	@Query(ROW + FROM + "where s.id = :studentId and c.id = :classId and f.feeMonth = :month order by f.id")
	List<FeeRow> findOfMonth(long studentId, long classId, LocalDate month, LocalDate today);

	/** Every fee of the student that is late, oldest first. */
	@Query(ROW + FROM + "where s.id = :studentId and f.dueDate < :today and " + BALANCE
			+ " > 0 order by f.dueDate, c.name, f.id")
	List<FeeRow> findOverdue(long studentId, LocalDate today);

	/** Students with a late fee about which parents were not told yet, or not since the given day. */
	@Query("select st from Student st where st.status = me.thirannikesh.classlink.entity.student.StudentStatus.ACTIVE "
			+ "and exists (select f.id " + FROM + "where s = st and f.dueDate < :today and f.reminders < :most "
			+ "and (f.remindedOn is null or f.remindedOn <= :since) and " + BALANCE + " > 0) order by st.id")
	List<Student> findToRemind(LocalDate today, LocalDate since, int most, Limit limit);

	@Query("""
			select coalesce(sum(f.amount), 0) from FeeRecord f
			where f.feeMonth = :month and (:classId is null or f.enrolment.tuitionClass.id = :classId)""")
	BigDecimal sumBilled(LocalDate month, Long classId);

	/** Counts the month the fee is for, not the day the money was received. */
	@Query("""
			select coalesce(sum(i.amount), 0) from PaymentItem i
			where i.payment.voidedAt is null and i.feeRecord.feeMonth = :month
			and (:classId is null or i.feeRecord.enrolment.tuitionClass.id = :classId)""")
	BigDecimal sumPaid(LocalDate month, Long classId);

	@Query("""
			select coalesce(sum(w.amount), 0) from FeeWaiver w
			where w.feeRecord.feeMonth = :month
			and (:classId is null or w.feeRecord.enrolment.tuitionClass.id = :classId)""")
	BigDecimal sumWaived(LocalDate month, Long classId);

	/** A student who leaves and comes back in the same month pays once. */
	@Query("""
			select count(f) > 0 from FeeRecord f
			where f.feeMonth = :month and f.enrolment.student = :student and f.enrolment.tuitionClass = :tuitionClass""")
	boolean isCharged(Student student, TuitionClass tuitionClass, LocalDate month);

	/** Enrolments of this month, from its first to its last day, that have no fee yet. */
	@Query("""
			select e from Enrolment e
			where e.startDate <= :last and (e.endDate is null or (e.endDate > :first and e.endDate > e.startDate))
			and not exists (select f.id from FeeRecord f
				where f.feeMonth = :first and f.enrolment.student = e.student and f.enrolment.tuitionClass = e.tuitionClass)
			order by e.startDate, e.id""")
	List<Enrolment> findNotCharged(LocalDate first, LocalDate last, Limit limit);

	/** Removes fees from this month on. A fee with a payment, even a voided one, or a waiver is kept. */
	@Modifying(flushAutomatically = true)
	@Query("""
			delete from FeeRecord f
			where f.enrolment = :enrolment and f.feeMonth >= :month
			and not exists (select i.id from PaymentItem i where i.feeRecord = f)
			and not exists (select w.id from FeeWaiver w where w.feeRecord = f)""")
	void deleteUnused(Enrolment enrolment, LocalDate month);
}
