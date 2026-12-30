package me.thirannikesh.classlink.service.impl.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsMessageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsUsageResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsMessage;
import me.thirannikesh.classlink.entity.notification.SmsStatus;
import me.thirannikesh.classlink.integration.sms.SmsProvider;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Result;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.notification.SmsMessageRepository;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.service.notification.SmsText;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class SmsServiceImpl implements SmsService {

	private static final Logger log = LoggerFactory.getLogger(SmsServiceImpl.class);

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");
	private static final LocalTime DAY_START = LocalTime.of(7, 0);
	private static final LocalTime DAY_END = LocalTime.of(20, 0);
	private static final int BATCH = 20;
	private static final int MAX_ATTEMPTS = 4;
	private static final Duration SENDING_TIMEOUT = Duration.ofMinutes(5);
	private static final List<SmsStatus> USED = List.of(SmsStatus.SENDING, SmsStatus.SENT, SmsStatus.UNCONFIRMED);

	private final SmsMessageRepository messages;
	private final InstituteRepository institutes;
	private final SmsProvider provider;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void queue(SmsEventType type, String eventKey, String recipient, Long userId, Language language,
			Map<String, String> values) {
		if (messages.existsByEventKeyAndRecipient(eventKey, recipient)) {
			return;
		}
		SmsMessage message = new SmsMessage();
		message.setEventType(type);
		message.setEventKey(eventKey);
		message.setRecipient(recipient);
		message.setUserId(userId);
		message.setLanguage(language);
		write(message, values);
		message.setPriority(type.getPriority());
		message.setNextAttemptAt(clock.instant());
		messages.save(message);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean changeWaiting(String eventKeyStart, String recipient,
			Function<Language, Map<String, String>> values) {
		List<SmsMessage> waiting = messages.findByEventKeyStartingWithAndRecipientAndStatus(eventKeyStart, recipient,
				SmsStatus.QUEUED);
		waiting.forEach(message -> write(message, values.apply(message.getLanguage())));
		return !waiting.isEmpty();
	}

	private static void write(SmsMessage message, Map<String, String> values) {
		String text = SmsText.fill(message.getEventType().defaultText(message.getLanguage()), values);
		message.setText(text);
		message.setParts(SmsText.parts(text));
	}

	@Override
	public void sendWaiting() {
		for (Long instituteId : messages.findInstitutesWithWork()) {
			try {
				TenantContext.runAs(instituteId, () -> sendForInstitute(instituteId));
			} catch (RuntimeException ex) {
				log.error("Sending SMS failed for institute {}", instituteId, ex);
			}
		}
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<SmsMessageResponse> search(SmsStatus status, String mobile, Pageable pageable) {
		return PageResponse.of(messages.search(status, mobilePart(mobile),
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())), SmsServiceImpl::toResponse);
	}

	/** Numbers are stored as +9477..., but people type 077... */
	private static String mobilePart(String mobile) {
		String digits = mobile == null ? "" : mobile.replaceAll("\\D", "").replaceFirst("^0", "");
		return digits.isEmpty() ? null : digits;
	}

	private static SmsMessageResponse toResponse(SmsMessage message) {
		// A code that still waits has its text in the database, and a provider might repeat it in its reason.
		boolean isCode = message.getEventType() == SmsEventType.ACCOUNT_CODE;
		return new SmsMessageResponse(message.getId(), message.getEventType(), message.getRecipient(),
				isCode ? null : message.getText(), message.getStatus(),
				message.getSentAt() == null ? message.getCreatedAt() : message.getSentAt(),
				isCode ? null : message.getFailureReason());
	}

	@Override
	@Transactional(readOnly = true)
	public SmsUsageResponse usage() {
		int limit = institutes.findById(TenantContext.require()).orElseThrow().getSmsLimit();
		return SmsUsageResponse.of(usedThisMonth(clock.instant().atZone(ZONE)), limit);
	}

	private long usedThisMonth(ZonedDateTime now) {
		return messages.countParts(USED, now.truncatedTo(ChronoUnit.DAYS).withDayOfMonth(1).toInstant());
	}

	private void sendForInstitute(long instituteId) {
		markStuckMessages();
		// Each message is marked SENDING and committed before the provider is called. If the server
		// stops during the call, the message becomes UNCONFIRMED and is not sent twice.
		for (SmsMessage message : claim(instituteId)) {
			Result result;
			try {
				result = provider.send(message.getRecipient(), message.getText());
			} catch (RuntimeException ex) {
				log.warn("SMS provider failed for message {}", message.getId(), ex);
				result = new Result(SmsProvider.Outcome.UNCLEAR, null, "No clear answer from the provider");
			}
			save(message.getId(), result);
		}
	}

	private List<SmsMessage> claim(long instituteId) {
		return transaction.execute(status -> {
			Instant now = clock.instant();
			ZonedDateTime local = now.atZone(ZONE);
			boolean testOnly = provider.isTestOnly();
			boolean daytime = testOnly || !local.toLocalTime().isBefore(DAY_START)
					&& local.toLocalTime().isBefore(DAY_END);
			int limit = institutes.findById(instituteId).orElseThrow().getSmsLimit();
			long used = usedThisMonth(local);

			// In test mode this also takes messages that were already waiting for the morning.
			Instant until = testOnly ? now.plus(Duration.ofDays(1)) : now;
			List<SmsMessage> ready = messages.findReady(until, Limit.of(BATCH));
			for (SmsMessage message : ready) {
				SmsEventType type = message.getEventType();
				if (!type.isUrgent() && !daytime) {
					message.setNextAttemptAt(nextMorning(local));
				} else if (!type.isIgnoresLimit() && used + message.getParts() > limit) {
					message.setStatus(SmsStatus.NOT_SENT_LIMIT);
				} else {
					message.setStatus(SmsStatus.SENDING);
					message.setAttempts(message.getAttempts() + 1);
					used += message.getParts();
				}
			}
			return ready.stream().filter(message -> message.getStatus() == SmsStatus.SENDING).toList();
		});
	}

	private void save(long messageId, Result result) {
		transaction.executeWithoutResult(status -> {
			SmsMessage message = messages.findById(messageId).orElseThrow();
			switch (result.outcome()) {
				case SENT -> {
					message.setStatus(SmsStatus.SENT);
					message.setProviderRef(result.reference());
					message.setSentAt(clock.instant());
				}
				case REFUSED -> {
					message.setFailureReason(result.reason());
					if (message.getAttempts() >= MAX_ATTEMPTS) {
						message.setStatus(SmsStatus.FAILED);
					} else {
						message.setStatus(SmsStatus.QUEUED);
						// Waits 1, 4 and then 16 minutes.
						long minutes = 1L << (2 * (message.getAttempts() - 1));
						message.setNextAttemptAt(clock.instant().plus(Duration.ofMinutes(minutes)));
					}
				}
				case UNCLEAR -> {
					message.setStatus(SmsStatus.UNCONFIRMED);
					message.setFailureReason(result.reason());
				}
			}
			eraseCode(message);
		});
	}

	private void markStuckMessages() {
		transaction.executeWithoutResult(status -> messages
				.findByStatusAndUpdatedAtBefore(SmsStatus.SENDING, clock.instant().minus(SENDING_TIMEOUT))
				.forEach(message -> {
					message.setStatus(SmsStatus.UNCONFIRMED);
					message.setFailureReason("The server stopped while sending");
					eraseCode(message);
				}));
	}

	private static void eraseCode(SmsMessage message) {
		if (message.getEventType() == SmsEventType.ACCOUNT_CODE && message.getStatus() != SmsStatus.QUEUED) {
			message.setText(null);
		}
	}

	private static Instant nextMorning(ZonedDateTime local) {
		ZonedDateTime morning = local.with(DAY_START);
		return (morning.isAfter(local) ? morning : morning.plusDays(1)).toInstant();
	}
}
