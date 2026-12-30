package me.thirannikesh.classlink.repository.audit;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.audit.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

	@Query("""
			select a from AuditLog a
			where (:from is null or a.createdAt >= :from) and (:before is null or a.createdAt < :before)
			and (:action is null or a.action = :action)
			and (:actor is null or a.actorName like concat('%', :actor, '%'))""")
	Page<AuditLog> search(Instant from, Instant before, AuditAction action, String actor, Pageable pageable);
}
