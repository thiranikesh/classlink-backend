package me.thirannikesh.classlink.service.audit;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.audit.AuditLogResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;

public interface AuditService {

	/** Must be called inside the transaction that makes the change, so both are saved or neither is. */
	void record(AuditAction action, String recordType, Long recordId, Map<String, Object> oldValues,
			Map<String, Object> newValues, String reason);

	/** Both dates are included, and are days in Sri Lanka. */
	PageResponse<AuditLogResponse> search(LocalDate from, LocalDate to, AuditAction action, String actor,
			Pageable pageable);
}
