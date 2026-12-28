package me.thirannikesh.classlink.service.impl.institute;

import java.util.Map;
import java.util.function.BiConsumer;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.dto.request.institute.LimitsRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.institute.InstituteResponse;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.mapper.institute.InstituteMapper;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.institute.PlatformInstituteService;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
public class PlatformInstituteServiceImpl implements PlatformInstituteService {

	private final InstituteRepository institutes;
	private final UserAccountRepository users;
	private final AuditService audit;
	private final SmsService sms;
	private final InstituteMapper mapper;
	private final TransactionTemplate transaction;
	private final InstituteAddresses addresses;

	public PlatformInstituteServiceImpl(InstituteRepository institutes, UserAccountRepository users,
			AuditService audit, SmsService sms, InstituteMapper mapper, TransactionTemplate transaction,
			InstituteAddresses addresses) {
		this.institutes = institutes;
		this.users = users;
		this.audit = audit;
		this.sms = sms;
		this.mapper = mapper;
		this.transaction = transaction;
		this.addresses = addresses;
	}

	@Override
	public PageResponse<InstituteResponse> search(InstituteStatus status, String search, Pageable pageable) {
		String text = search == null || search.isBlank() ? null : search.trim();
		return PageResponse.of(institutes.search(status, text, pageable), mapper::toSummary);
	}

	@Override
	public InstituteResponse get(long instituteId) {
		return change(instituteId, (institute, owner) -> {
		});
	}

	@Override
	public InstituteResponse approve(long instituteId) {
		return change(instituteId, (institute, owner) -> {
			move(institute, InstituteStatus.PENDING, InstituteStatus.ACTIVE, AuditAction.INSTITUTE_APPROVED, null);
			sms.queue(SmsEventType.INSTITUTE_APPROVED, "institute-approved", owner.getMobile(), owner.getId(),
					owner.getLanguage(), Map.of("institute", institute.getName(), "link",
							addresses.of(institute.getCode(), "/set-password")));
		});
	}

	@Override
	public InstituteResponse reject(long instituteId, String reason) {
		return change(instituteId, (institute, owner) -> {
			move(institute, InstituteStatus.PENDING, InstituteStatus.REJECTED, AuditAction.INSTITUTE_REJECTED, reason);
			institute.setRejectionReason(reason);
			sms.queue(SmsEventType.INSTITUTE_REJECTED, "institute-rejected", owner.getMobile(), owner.getId(),
					owner.getLanguage(), Map.of("institute", institute.getName(), "reason", reason));
		});
	}

	/** Login checks the institute's status on every request, so its users are stopped at once. */
	@Override
	public InstituteResponse suspend(long instituteId, String reason) {
		return change(instituteId, (institute, owner) -> move(institute, InstituteStatus.ACTIVE,
				InstituteStatus.SUSPENDED, AuditAction.INSTITUTE_SUSPENDED, reason));
	}

	@Override
	public InstituteResponse reactivate(long instituteId) {
		return change(instituteId, (institute, owner) -> move(institute, InstituteStatus.SUSPENDED,
				InstituteStatus.ACTIVE, AuditAction.INSTITUTE_REACTIVATED, null));
	}

	@Override
	public InstituteResponse changeLimits(long instituteId, LimitsRequest request) {
		return change(instituteId, (institute, owner) -> {
			audit.record(AuditAction.INSTITUTE_LIMITS_CHANGED, "institute", institute.getId(),
					Map.of("smsLimit", institute.getSmsLimit(), "aiLimit", institute.getAiLimit()),
					Map.of("smsLimit", request.smsLimit(), "aiLimit", request.aiLimit()), null);
			institute.setSmsLimit(request.smsLimit());
			institute.setAiLimit(request.aiLimit());
		});
	}

	private void move(Institute institute, InstituteStatus from, InstituteStatus to, AuditAction action,
			String reason) {
		if (institute.getStatus() != from) {
			throw new ConflictException("INSTITUTE_STATUS", "This is not possible while the institute is "
					+ institute.getStatus().name().toLowerCase());
		}
		institute.setStatus(to);
		audit.record(action, "institute", institute.getId(), Map.of("status", from), Map.of("status", to), reason);
	}

	/** Runs the change in one transaction that belongs to the institute being changed. */
	private InstituteResponse change(long instituteId, BiConsumer<Institute, UserAccount> work) {
		return TenantContext.callAs(instituteId, () -> transaction.execute(status -> {
			Institute institute = institutes.findById(instituteId).orElseThrow(
					() -> new ResourceNotFoundException("INSTITUTE_NOT_FOUND", "The institute was not found"));
			UserAccount owner = users.findFirstByRoleOrderById(Role.OWNER).orElseThrow();
			work.accept(institute, owner);
			return mapper.toResponse(institute, owner);
		}));
	}
}
