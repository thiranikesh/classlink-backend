package me.thirannikesh.classlink.controller.notification;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsMessageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsUsageResponse;
import me.thirannikesh.classlink.entity.notification.SmsStatus;
import me.thirannikesh.classlink.service.notification.SmsService;

@RestController
@RequestMapping("/api/v1/sms")
@RequiredArgsConstructor
public class SmsController {

	private final SmsService service;

	/** Newest first. */
	@GetMapping
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	PageResponse<SmsMessageResponse> search(@RequestParam(required = false) SmsStatus status,
			@RequestParam(required = false) String mobile, Pageable pageable) {
		return service.search(status, mobile, pageable);
	}

	@GetMapping("/usage")
	@PreAuthorize("hasRole('OWNER')")
	SmsUsageResponse usage() {
		return service.usage();
	}
}
