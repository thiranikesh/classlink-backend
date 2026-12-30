package me.thirannikesh.classlink.job;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.notification.SmsService;

@Component
@RequiredArgsConstructor
public class SmsSendingJob {

	private final SmsService smsService;

	@Scheduled(fixedDelay = 5000)
	void sendWaitingMessages() {
		smsService.sendWaiting();
	}
}
