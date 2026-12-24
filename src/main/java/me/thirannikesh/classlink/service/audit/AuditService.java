package me.thirannikesh.classlink.service.audit;

import java.util.Map;

import me.thirannikesh.classlink.entity.audit.AuditAction;

public interface AuditService {

	/** Must be called inside the transaction that makes the change, so both are saved or neither is. */
	void record(AuditAction action, String recordType, Long recordId, Map<String, Object> oldValues,
			Map<String, Object> newValues, String reason);
}
