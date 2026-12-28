package me.thirannikesh.classlink.service.impl.account;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.dto.request.account.StaffRequest;
import me.thirannikesh.classlink.dto.request.account.StaffUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.account.StaffResponse;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.RefreshTokenRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.account.StaffService;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
public class StaffServiceImpl implements StaffService {

	private static final List<Role> STAFF_ROLES = List.of(Role.OFFICE, Role.TEACHER);

	private final UserAccountRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final InstituteRepository institutes;
	private final AuditService audit;
	private final SmsService sms;
	private final Clock clock;
	private final InstituteAddresses addresses;

	public StaffServiceImpl(UserAccountRepository users, RefreshTokenRepository refreshTokens,
			InstituteRepository institutes, AuditService audit, SmsService sms, Clock clock,
			InstituteAddresses addresses) {
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.institutes = institutes;
		this.audit = audit;
		this.sms = sms;
		this.clock = clock;
		this.addresses = addresses;
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<StaffResponse> search(Role role, String search, Pageable pageable) {
		List<Role> roles = role == null ? STAFF_ROLES : STAFF_ROLES.stream().filter(role::equals).toList();
		String text = search == null || search.isBlank() ? null : search.trim();
		return PageResponse.of(users.search(roles, text, pageable), StaffServiceImpl::toResponse);
	}

	@Override
	@Transactional
	public StaffResponse create(StaffRequest request) {
		requireStaffRole(request.role());
		String username = Usernames.normalise(request.email());
		if (users.existsByUsername(username)) {
			throw new ConflictException("EMAIL_TAKEN", "Another account already uses this email");
		}
		UserAccount user = new UserAccount();
		user.setUsername(username);
		user.setEmail(request.email().trim());
		user.setFullName(request.fullName().trim());
		user.setMobile(PhoneNumbers.mobile(request.mobile()));
		user.setRole(request.role());
		user.setLanguage(request.language());
		users.save(user);

		audit.record(AuditAction.ACCOUNT_CREATED, "user_account", user.getId(), null,
				Map.of("username", username, "role", user.getRole()), null);
		Institute institute = institutes.findById(TenantContext.require()).orElseThrow();
		sms.queue(SmsEventType.ACCOUNT_CREATED, "account-created:" + user.getId(), user.getMobile(), user.getId(),
				user.getLanguage(), Map.of("institute", institute.getName(), "username", username, "link",
						addresses.of(institute.getCode(), "/set-password")));
		return toResponse(user);
	}

	@Override
	@Transactional
	public StaffResponse update(long id, StaffUpdateRequest request) {
		requireStaffRole(request.role());
		UserAccount user = users.findById(id).filter(found -> STAFF_ROLES.contains(found.getRole()))
				.orElseThrow(() -> new ResourceNotFoundException("STAFF_NOT_FOUND", "The person was not found"));
		boolean statusChanged = user.getStatus() != request.status();
		boolean roleChanged = user.getRole() != request.role();
		if (statusChanged) {
			audit.record(request.status() == AccountStatus.ACTIVE ? AuditAction.ACCOUNT_REACTIVATED
					: AuditAction.ACCOUNT_DEACTIVATED, "user_account", id, Map.of("status", user.getStatus()),
					Map.of("status", request.status()), null);
		}
		if (roleChanged) {
			audit.record(AuditAction.ACCOUNT_ROLE_CHANGED, "user_account", id, Map.of("role", user.getRole()),
					Map.of("role", request.role()), null);
		}
		user.setFullName(request.fullName().trim());
		user.setMobile(PhoneNumbers.mobile(request.mobile()));
		user.setRole(request.role());
		user.setStatus(request.status());
		StaffResponse response = toResponse(user);
		if (statusChanged || roleChanged) {
			// Ends every login of this person immediately (ACC-6).
			user.setTokenVersion(user.getTokenVersion() + 1);
			refreshTokens.revokeAllForUser(TenantContext.require(), id, clock.instant());
		}
		return response;
	}

	@Override
	@Transactional
	public void changeLanguage(long userId, Language language) {
		users.findById(userId).orElseThrow().setLanguage(language);
	}

	private static void requireStaffRole(Role role) {
		if (!STAFF_ROLES.contains(role)) {
			throw new BusinessRuleException("INVALID_STAFF_ROLE", "Choose office staff or teacher");
		}
	}

	private static StaffResponse toResponse(UserAccount user) {
		return new StaffResponse(user.getId(), user.getFullName(), user.getEmail(), user.getMobile(), user.getRole(),
				user.getStatus(), user.getPasswordHash() != null);
	}
}
