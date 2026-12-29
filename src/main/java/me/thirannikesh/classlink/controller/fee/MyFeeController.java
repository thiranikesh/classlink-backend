package me.thirannikesh.classlink.controller.fee;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeResponse;
import me.thirannikesh.classlink.dto.response.fee.PaymentResponse;
import me.thirannikesh.classlink.dto.response.fee.ReceiptResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.fee.FeeService;
import me.thirannikesh.classlink.service.fee.PaymentService;

/** Fees and receipts for the student, or for a parent who gives the child (FEE-14). */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("hasAnyRole('STUDENT', 'PARENT')")
@RequiredArgsConstructor
public class MyFeeController {

	private final FeeService fees;
	private final PaymentService payments;

	@GetMapping("/fees")
	PageResponse<FeeResponse> fees(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) Long studentId, @PageableDefault(size = 20) Pageable pageable) {
		return fees.findOwn(user, studentId, pageable);
	}

	@GetMapping("/payments")
	PageResponse<PaymentResponse> payments(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) Long studentId, @PageableDefault(size = 20) Pageable pageable) {
		return payments.findOwn(user, studentId, pageable);
	}

	@GetMapping("/payments/{id}/receipt")
	ReceiptResponse receipt(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return payments.getOwnReceipt(user, id);
	}
}
