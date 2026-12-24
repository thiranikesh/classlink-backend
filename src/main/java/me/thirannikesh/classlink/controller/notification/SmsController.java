package me.thirannikesh.classlink.controller.notification;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.notification.SmsUsageResponse;
import me.thirannikesh.classlink.service.notification.SmsService;

@RestController
@RequestMapping("/api/v1/sms")
@RequiredArgsConstructor
public class SmsController {

	private final SmsService service;

	@GetMapping("/usage")
	@PreAuthorize("hasRole('OWNER')")
	SmsUsageResponse usage() {
		return service.usage();
	}
}
