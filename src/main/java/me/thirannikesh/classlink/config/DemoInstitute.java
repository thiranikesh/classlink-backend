package me.thirannikesh.classlink.config;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.integration.sms.SmsProvider;
import me.thirannikesh.classlink.service.demo.DemoInstituteService;

/** Creates the demo institute at the first start with DEMO_ENABLED=true. Off unless turned on. */
@Component
@ConditionalOnProperty(name = "classlink.demo.enabled", havingValue = "true")
public class DemoInstitute implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoInstitute.class);

	private final DemoInstituteService service;
	private final InstituteAddresses addresses;
	private final String password;

	/** Checks the settings here, because jobs may already send SMS when run is called. */
	public DemoInstitute(DemoInstituteService service, SmsProvider smsProvider, InstituteAddresses addresses,
			@Value("${classlink.demo.password}") String password) {
		if (password.length() < 10 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new IllegalStateException("DEMO_PASSWORD must have 10 to 72 characters");
		}
		if (!smsProvider.isTestOnly()) {
			// The invented numbers could belong to real people.
			throw new IllegalStateException("DEMO_ENABLED needs SMS_PROVIDER=log, so that no real SMS are sent");
		}
		this.service = service;
		this.addresses = addresses;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		boolean created = service.createIfMissing(InstituteAddresses.DEMO, password);
		log.info(created ? "Created the demo institute: {}" : "The demo institute exists already: {}",
				addresses.of(InstituteAddresses.DEMO, "/login"));
	}
}
