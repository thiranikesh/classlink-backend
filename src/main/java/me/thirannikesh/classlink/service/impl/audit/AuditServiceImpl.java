package me.thirannikesh.classlink.service.impl.audit;

import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.audit.AuditLog;
import me.thirannikesh.classlink.repository.audit.AuditLogRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;

@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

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
}
