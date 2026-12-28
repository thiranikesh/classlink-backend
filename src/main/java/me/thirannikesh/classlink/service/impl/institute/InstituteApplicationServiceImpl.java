package me.thirannikesh.classlink.service.impl.institute;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.dto.request.institute.InstituteApplicationRequest;
import me.thirannikesh.classlink.entity.account.CodePurpose;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ExternalServiceException;
import me.thirannikesh.classlink.integration.sms.SmsProvider;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.account.OneTimeCodeService;
import me.thirannikesh.classlink.service.institute.InstituteApplicationService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
public class InstituteApplicationServiceImpl implements InstituteApplicationService {

	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final GradeBoundaryRepository grades;
	private final UserAccountRepository users;
	private final OneTimeCodeService codes;
	private final SmsProvider smsProvider;
	private final TransactionTemplate transaction;
	private final int smsLimit;
	private final int aiLimit;

	public InstituteApplicationServiceImpl(InstituteRepository institutes, InstituteSettingRepository settings,
			GradeBoundaryRepository grades, UserAccountRepository users, OneTimeCodeService codes,
			SmsProvider smsProvider, TransactionTemplate transaction,
			@Value("${classlink.institute.default-sms-limit}") int smsLimit,
			@Value("${classlink.institute.default-ai-limit}") int aiLimit) {
		this.institutes = institutes;
		this.settings = settings;
		this.grades = grades;
		this.users = users;
		this.codes = codes;
		this.smsProvider = smsProvider;
		this.transaction = transaction;
		this.smsLimit = smsLimit;
		this.aiLimit = aiLimit;
	}

	/** Sent directly, because the SMS queue belongs to institutes and this person has none yet. */
	@Override
	public void sendVerificationCode(String mobile) {
		String number = PhoneNumbers.mobile(mobile);
		String code = codes.create(CodePurpose.APPLICATION, number, null, null);
		SmsProvider.Result result;
		try {
			result = smsProvider.send(number, "ClassLink: your code is " + code + ". It works for 10 minutes.");
		} catch (RuntimeException ex) {
			throw new ExternalServiceException("SMS_UNAVAILABLE", "The code could not be sent. Try again shortly");
		}
		if (result.outcome() == SmsProvider.Outcome.REFUSED) {
			throw new ExternalServiceException("SMS_UNAVAILABLE", "The code could not be sent. Try again shortly");
		}
	}

	@Override
	public void apply(InstituteApplicationRequest request) {
		String mobile = PhoneNumbers.mobile(request.ownerMobile());
		String contactPhone = PhoneNumbers.phone(request.contactPhone());
		if (InstituteAddresses.isReserved(request.code()) || institutes.existsByCode(request.code())) {
			throw new ConflictException("INSTITUTE_CODE_TAKEN", "Another institute already uses this code");
		}
		codes.use(CodePurpose.APPLICATION, mobile, null, request.verificationCode());

		Institute institute = new Institute();
		institute.setCode(request.code());
		institute.setName(request.name().trim());
		institute.setAddress(request.address().trim());
		institute.setContactPhone(contactPhone);
		institute.setSmsLimit(smsLimit);
		institute.setAiLimit(aiLimit);
		Institute saved = institutes.saveAndFlush(institute);
		try {
			// A second transaction, because Hibernate needs the new institute's ID before it opens.
			TenantContext.runAs(saved.getId(),
					() -> transaction.executeWithoutResult(status -> createContents(request, mobile)));
		} catch (RuntimeException ex) {
			institutes.deleteById(saved.getId());
			throw ex;
		}
	}

	private void createContents(InstituteApplicationRequest request, String mobile) {
		settings.save(new InstituteSetting());
		grades.saveAll(List.of(new GradeBoundary("A", 75), new GradeBoundary("B", 65), new GradeBoundary("C", 50),
				new GradeBoundary("S", 35), new GradeBoundary("W", 0)));
		UserAccount owner = new UserAccount();
		owner.setRole(Role.OWNER);
		owner.setUsername(Usernames.normalise(request.ownerEmail()));
		owner.setEmail(request.ownerEmail().trim());
		owner.setFullName(request.ownerName().trim());
		owner.setMobile(mobile);
		owner.setLanguage(request.language());
		users.save(owner);
	}
}
