package me.thirannikesh.classlink.service.impl.demo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.demo.DemoInstituteService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
public class DemoInstituteServiceImpl implements DemoInstituteService {

	private final InstituteRepository institutes;
	private final UserAccountRepository users;
	private final DemoData data;
	private final PasswordEncoder passwords;
	private final TransactionTemplate transaction;
	private final int smsLimit;
	private final int aiLimit;

	public DemoInstituteServiceImpl(InstituteRepository institutes, UserAccountRepository users, DemoData data,
			PasswordEncoder passwords, TransactionTemplate transaction, @Value("${classlink.institute.default-sms-limit}") int smsLimit,
			@Value("${classlink.institute.default-ai-limit}") int aiLimit) {
		this.institutes = institutes;
		this.users = users;
		this.data = data;
		this.passwords = passwords;
		this.transaction = transaction;
		this.smsLimit = smsLimit;
		this.aiLimit = aiLimit;
	}

	@Override
	public boolean createIfMissing(String code, String password) {
		Institute existing = institutes.findByCode(code).orElse(null);
		if (existing != null && !isUnfinished(existing)) {
			return false;
		}
		String passwordHash = passwords.encode(password);
		if (existing != null) {
			institutes.delete(existing);
		}
		Institute institute = new Institute();
		institute.setCode(code);
		institute.setName("Demo Institute");
		institute.setAddress("12 Example Road, Colombo");
		institute.setContactPhone("+94110000000");
		institute.setReceiptFooter("Demo receipt. No real payment was made.");
		institute.setSmsLimit(smsLimit);
		institute.setAiLimit(aiLimit);
		long id = institutes.saveAndFlush(institute).getId();
		try {
			// A second transaction, because Hibernate needs the new institute's ID before it opens.
			TenantContext.runAs(id, () -> transaction.executeWithoutResult(status -> {
				Institute saved = institutes.lockForChange(id).orElseThrow();
				data.fill(saved, passwordHash);
				// Only now, so that no job works on a half-filled institute.
				saved.setStatus(InstituteStatus.ACTIVE);
			}));
		} catch (RuntimeException ex) {
			try {
				institutes.deleteById(id);
			} catch (RuntimeException cleanUp) {
				ex.addSuppressed(cleanUp);
			}
			throw ex;
		}
		return true;
	}

	/** The server stopped while the institute was being filled. A real one always has an owner. */
	private boolean isUnfinished(Institute institute) {
		return institute.getStatus() == InstituteStatus.PENDING
				&& TenantContext.callAs(institute.getId(), users::count) == 0;
	}
}
