package me.thirannikesh.classlink.config;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import me.thirannikesh.classlink.entity.account.PlatformAdmin;
import me.thirannikesh.classlink.repository.account.PlatformAdminRepository;

/** Creates the first platform admin from the settings. Does nothing once any admin exists. */
@Component
public class FirstPlatformAdmin implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(FirstPlatformAdmin.class);

	private final PlatformAdminRepository admins;
	private final PasswordEncoder passwords;
	private final String email;
	private final String password;

	public FirstPlatformAdmin(PlatformAdminRepository admins, PasswordEncoder passwords,
			@Value("${classlink.platform-admin.email}") String email,
			@Value("${classlink.platform-admin.password}") String password) {
		this.admins = admins;
		this.passwords = passwords;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (email.isBlank() || admins.count() > 0) {
			return;
		}
		if (password.length() < 10 || password.length() > 72) {
			throw new IllegalStateException("PLATFORM_ADMIN_PASSWORD must have 10 to 72 characters");
		}
		PlatformAdmin admin = new PlatformAdmin();
		admin.setEmail(email.trim().toLowerCase(Locale.ROOT));
		admin.setFullName("Platform Admin");
		admin.setPasswordHash(passwords.encode(password));
		admins.save(admin);
		log.info("Created the first platform admin");
	}
}
