package me.thirannikesh.classlink.service.impl.student;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.repository.account.RefreshTokenRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.service.student.StudentLoginService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StudentLoginServiceImpl implements StudentLoginService {

	private final UserAccountRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final StudentRepository students;
	private final InstituteRepository institutes;
	private final AuditService audit;
	private final SmsService sms;
	private final InstituteAddresses addresses;
	private final Clock clock;

	@Override
	public void saveStudentLogin(Student student, Language language) {
		// Without a phone, a student is reached through the primary parent (ACC-4).
		String mobile = student.getMobile() != null ? student.getMobile()
				: student.getParents().stream().filter(StudentParent::isPrimary)
						.map(link -> link.getParent().getMobile()).findFirst().orElse(null);
		student.setUser(save(student.getUser(), Role.STUDENT, student.getStudentNo(), student.getFullName(), mobile,
				student.getStatus() == StudentStatus.ACTIVE, language));
	}

	@Override
	public void saveParentLogin(Parent parent, Language language) {
		boolean mobileChanged = parent.getUser() != null
				&& !parent.getMobile().equals(parent.getUser().getMobile());
		parent.setUser(save(parent.getUser(), Role.PARENT, parent.getMobile(), parent.getFullName(),
				parent.getMobile(), students.hasActiveChild(parent), language));
		if (mobileChanged) {
			// Brothers and sisters without a phone receive their codes on this number too.
			students.findReachedThrough(parent).forEach(student -> saveStudentLogin(student, null));
		}
	}

	private UserAccount save(UserAccount existing, Role role, String shownUsername, String fullName, String mobile,
			boolean active, Language language) {
		boolean isNew = existing == null;
		UserAccount user = isNew ? new UserAccount() : existing;
		String username = Usernames.normalise(shownUsername);
		AccountStatus status = active ? AccountStatus.ACTIVE : AccountStatus.INACTIVE;
		boolean statusChanged = !isNew && user.getStatus() != status;
		boolean usernameChanged = !isNew && !user.getUsername().equals(username);
		boolean mobileChanged = !Objects.equals(user.getMobile(), mobile);
		if (statusChanged) {
			audit.record(active ? AuditAction.ACCOUNT_REACTIVATED : AuditAction.ACCOUNT_DEACTIVATED, "user_account",
					user.getId(), Map.of("status", user.getStatus()), Map.of("status", status), null);
		}
		if (usernameChanged && !user.getFullName().equalsIgnoreCase(fullName)) {
			// A new name and number mean a different person, who must not share the old one's password.
			user.setPasswordHash(null);
		}
		user.setUsername(username);
		user.setFullName(fullName);
		user.setMobile(mobile);
		user.setStatus(status);
		if (isNew) {
			user.setRole(role);
			user.setLanguage(language == null ? Language.EN : language);
			users.save(user);
			audit.record(AuditAction.ACCOUNT_CREATED, "user_account", user.getId(), null,
					Map.of("username", username, "role", role), null);
		}
		if (statusChanged || usernameChanged) {
			// Ends every login of this person immediately (ACC-6).
			user.setTokenVersion(user.getTokenVersion() + 1);
			refreshTokens.revokeAllForUser(TenantContext.require(), user.getId(), clock.instant());
		}
		if (active && mobile != null && user.getPasswordHash() == null && (isNew || statusChanged || mobileChanged)) {
			invite(user, role == Role.PARENT ? mobile.replaceFirst("^\\+94", "0") : shownUsername);
		}
		return user;
	}

	/** The queue skips a message that this number has already had. */
	private void invite(UserAccount user, String shownUsername) {
		Institute institute = institutes.findById(TenantContext.require()).orElseThrow();
		sms.queue(SmsEventType.ACCOUNT_CREATED, "account-created:" + user.getId(), user.getMobile(), user.getId(),
				user.getLanguage(), Map.of("institute", institute.getName(), "username", shownUsername, "link",
						addresses.of(institute.getCode(), "/set-password")));
	}
}
