package me.thirannikesh.classlink.integration.sms;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** For development only: prints messages, including login codes, instead of sending them. */
@Component
@ConditionalOnProperty(name = "classlink.sms.provider", havingValue = "log")
public class LogSmsProvider implements SmsProvider {

	private static final Logger log = LoggerFactory.getLogger(LogSmsProvider.class);

	@Override
	public Result send(String recipient, String text) {
		log.info("SMS (not really sent) to {}: {}", recipient, text);
		return new Result(Outcome.SENT, "log-" + UUID.randomUUID(), null);
	}

	@Override
	public boolean isTestOnly() {
		return true;
	}
}
