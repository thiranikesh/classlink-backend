package me.thirannikesh.classlink.service.impl.audit;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.audit.AuditLogResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.audit.AuditLog;
import me.thirannikesh.classlink.repository.audit.AuditLogRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;

@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	private final AuditLogRepository auditLogs;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditAction action, String recordType, Long recordId, Map<String, Object> oldValues,
			Map<String, Object> newValues, String reason) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUser user)) {
			throw new IllegalStateException("An audited change needs a logged-in user");
		}
		auditLogs.save(new AuditLog(user.id(), user.fullName(), user.role(), action, recordType, recordId,
				oldValues, newValues, reason));
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<AuditLogResponse> search(LocalDate from, LocalDate to, AuditAction action, String actor,
			Pageable pageable) {
		Instant start = from == null ? null : from.atStartOfDay(ZONE).toInstant();
		Instant before = to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant();
		String name = actor == null || actor.isBlank() ? null : actor.trim();
		return PageResponse.of(auditLogs.search(start, before, action, name, pageable), AuditServiceImpl::toResponse);
	}

	private static AuditLogResponse toResponse(AuditLog entry) {
		return new AuditLogResponse(entry.getId(), entry.getCreatedAt(), entry.getActorName(), entry.getActorRole(),
				entry.getAction(), entry.getRecordType(), entry.getRecordId(), entry.getOldValues(),
				entry.getNewValues(), entry.getReason());
	}
}
