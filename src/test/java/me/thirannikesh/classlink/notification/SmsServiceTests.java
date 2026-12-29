package me.thirannikesh.classlink.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsMessage;
import me.thirannikesh.classlink.entity.notification.SmsStatus;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Outcome;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Result;
import me.thirannikesh.classlink.repository.notification.SmsMessageRepository;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.service.notification.SmsText;
import me.thirannikesh.classlink.tenant.TenantContext;

class SmsServiceTests extends IntegrationTest {

	@Autowired
	private SmsService sms;
	@Autowired
	private SmsMessageRepository messages;
	@Autowired
	private TransactionTemplate transaction;

	private Institute institute;
	private String mobile;

	@BeforeEach
	void createInstitute() {
		institute = newInstitute();
		mobile = randomMobile();
	}

	@Test
	void sendsOnceAndErasesTheCode() {
		answer(new Result(Outcome.SENT, "ref-1", null));
		queueCode();
		queueCode();
		sms.sendWaiting();
		sms.sendWaiting();

		verify(smsProvider, times(1)).send(eq(mobile), contains("123456"));
		SmsMessage message = onlyMessage();
		assertThat(message.getStatus()).isEqualTo(SmsStatus.SENT);
		assertThat(message.getProviderRef()).isEqualTo("ref-1");
		assertThat(message.getText()).isNull();
	}

	@Test
	void retriesARefusedMessageThenGivesUp() {
		answer(new Result(Outcome.REFUSED, null, "No credit"));
		queueCode();
		for (int i = 0; i < 6; i++) {
			sms.sendWaiting();
			jdbc.update("update sms_message set next_attempt_at = now() - interval 1 day where recipient = ?", mobile);
		}

		verify(smsProvider, times(4)).send(eq(mobile), any());
		assertThat(onlyMessage().getStatus()).isEqualTo(SmsStatus.FAILED);
	}

	@Test
	void doesNotRepeatAMessageThatMayHaveBeenSent() {
		when(smsProvider.send(eq(mobile), any())).thenThrow(new IllegalStateException("timeout"));
		queueCode();
		sms.sendWaiting();
		sms.sendWaiting();

		verify(smsProvider, times(1)).send(eq(mobile), any());
		assertThat(onlyMessage().getStatus()).isEqualTo(SmsStatus.UNCONFIRMED);
	}

	@Test
	void onlyTestModeSendsMessagesThatWaitForTheMorning() {
		answer(new Result(Outcome.SENT, "ref-1", null));
		TenantContext.runAs(institute.getId(), () -> transaction.executeWithoutResult(status -> sms.queue(
				SmsEventType.MARKS_PUBLISHED, "marks:1", mobile, null, Language.EN,
				Map.of("institute", "Test", "student", "Amara", "exam", "Term test", "class", "Maths", "result", "80", "login", ""))));
		jdbc.update("update sms_message set next_attempt_at = now() + interval 10 hour where recipient = ?", mobile);
		sms.sendWaiting();
		verify(smsProvider, never()).send(eq(mobile), any());

		when(smsProvider.isTestOnly()).thenReturn(true);
		sms.sendWaiting();
		sms.sendWaiting();
		verify(smsProvider, times(1)).send(eq(mobile), contains("Amara"));
		assertThat(onlyMessage().getStatus()).isEqualTo(SmsStatus.SENT);
	}

	@Test
	void sendsNothingForASuspendedInstitute() {
		queueCode();
		institute.setStatus(InstituteStatus.SUSPENDED);
		institutes.saveAndFlush(institute);
		sms.sendWaiting();

		verify(smsProvider, never()).send(eq(mobile), any());
	}

	@Test
	void mustBeQueuedTogetherWithTheChange() {
		assertThatThrownBy(() -> TenantContext.runAs(institute.getId(), this::queueInCurrentTransaction))
				.isInstanceOf(IllegalTransactionStateException.class);
	}

	@Test
	void countsPartsForEnglishAndSinhala() {
		assertThat(SmsText.parts("a".repeat(160))).isEqualTo(1);
		assertThat(SmsText.parts("a".repeat(161))).isEqualTo(2);
		assertThat(SmsText.parts("අ".repeat(70))).isEqualTo(1);
		assertThat(SmsText.parts("අ".repeat(71))).isEqualTo(2);
		assertThat(SmsText.parts("€".repeat(81))).isEqualTo(2);
	}

	private void answer(Result result) {
		when(smsProvider.send(eq(mobile), any())).thenReturn(result);
	}

	private void queueCode() {
		TenantContext.runAs(institute.getId(),
				() -> transaction.executeWithoutResult(status -> queueInCurrentTransaction()));
	}

	private void queueInCurrentTransaction() {
		sms.queue(SmsEventType.ACCOUNT_CODE, "code:1", mobile, null, Language.EN,
				Map.of("institute", "Test", "code", "123456"));
	}

	private SmsMessage onlyMessage() {
		return TenantContext.callAs(institute.getId(), () -> {
			assertThat(messages.findAll()).hasSize(1);
			return messages.findAll().get(0);
		});
	}
}
