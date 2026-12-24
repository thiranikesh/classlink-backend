package me.thirannikesh.classlink.dto.response.audit;

import java.time.Instant;
import java.util.Map;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.audit.AuditAction;

public record AuditLogResponse(long id, Instant createdAt, String actorName, Role actorRole, AuditAction action,
		String recordType, Long recordId, Map<String, Object> oldValues, Map<String, Object> newValues,
		String reason) {
}
