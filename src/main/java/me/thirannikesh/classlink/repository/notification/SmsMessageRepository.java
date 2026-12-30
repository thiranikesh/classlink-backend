package me.thirannikesh.classlink.repository.notification;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.notification.SmsMessage;
import me.thirannikesh.classlink.entity.notification.SmsStatus;

public interface SmsMessageRepository extends JpaRepository<SmsMessage, Long> {

	boolean existsByEventKeyAndRecipient(String eventKey, String recipient);

	/**
	 * Deliberately not limited to one institute: it tells the sender which institutes have work.
	 * It returns institute IDs only, and nothing is sent for a suspended institute (INS-4).
	 */
	@Query(nativeQuery = true, value = """
			select distinct m.institute_id from sms_message m
			join institute i on i.id = m.institute_id
			where m.status in ('QUEUED', 'SENDING') and i.status <> 'SUSPENDED'""")
	List<Long> findInstitutesWithWork();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select m from SmsMessage m
			where m.status = me.thirannikesh.classlink.entity.notification.SmsStatus.QUEUED
			and m.nextAttemptAt <= :now
			order by m.priority, m.id""")
	List<SmsMessage> findReady(Instant now, Limit limit);

	@Query("""
			select m from SmsMessage m
			where (:status is null or m.status = :status)
			and (:mobile is null or m.recipient like concat('%', :mobile, '%'))
			order by m.id desc""")
	Page<SmsMessage> search(SmsStatus status, String mobile, Pageable pageable);

	/** Locked, so that the sender does not take a message while its text is changed. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	List<SmsMessage> findByEventKeyStartingWithAndRecipientAndStatus(String eventKeyStart, String recipient,
			SmsStatus status);

	List<SmsMessage> findByStatusAndUpdatedAtBefore(SmsStatus status, Instant time);

	@Query("select coalesce(sum(m.parts), 0) from SmsMessage m where m.status in :statuses and m.createdAt >= :from")
	long countParts(Collection<SmsStatus> statuses, Instant from);
}
