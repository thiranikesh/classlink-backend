package me.thirannikesh.classlink.controller.fee;

import java.time.YearMonth;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.fee.PaymentRequest;
import me.thirannikesh.classlink.dto.request.fee.VoidRequest;
import me.thirannikesh.classlink.dto.request.fee.WaiverRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeSummaryResponse;
import me.thirannikesh.classlink.dto.response.fee.PaymentResponse;
import me.thirannikesh.classlink.dto.response.fee.ReceiptResponse;
import me.thirannikesh.classlink.entity.fee.FeeStatus;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.fee.FeeService;
import me.thirannikesh.classlink.service.fee.PaymentService;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
@RequiredArgsConstructor
public class FeeController {

	private final FeeService fees;
	private final PaymentService payments;

	/** The month is written as 2026-12. */
	@GetMapping("/fee-records")
	PageResponse<FeeResponse> search(@RequestParam(required = false) YearMonth month,
			@RequestParam(required = false) Long classId, @RequestParam(required = false) Long studentId,
			@RequestParam(required = false) String search, @RequestParam(defaultValue = "false") boolean toPay,
			@RequestParam(required = false) FeeStatus status, @PageableDefault(size = 20) Pageable pageable) {
		return fees.search(month, classId, studentId, search, toPay, status, pageable);
	}

	@GetMapping("/fee-records/summary")
	FeeSummaryResponse summary(@RequestParam YearMonth month, @RequestParam(required = false) Long classId) {
		return fees.summary(month, classId);
	}

	@PostMapping("/fee-records/{id}/waivers")
	@ResponseStatus(HttpStatus.CREATED)
	FeeResponse waive(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody WaiverRequest request) {
		return fees.waive(user, id, request);
	}

	@GetMapping("/payments")
	PageResponse<PaymentResponse> payments(@RequestParam(required = false) Long studentId,
			@RequestParam(required = false) String search, @PageableDefault(size = 20) Pageable pageable) {
		return payments.search(studentId, search, pageable);
	}

	@PostMapping("/payments")
	@ResponseStatus(HttpStatus.CREATED)
	ReceiptResponse pay(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody PaymentRequest request) {
		return payments.record(user, request);
	}

	@GetMapping("/payments/{id}/receipt")
	ReceiptResponse receipt(@PathVariable long id) {
		return payments.getReceipt(id);
	}

	@PostMapping("/payments/{id}/void")
	ReceiptResponse voidPayment(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody VoidRequest request) {
		return payments.voidPayment(user, id, request.reason());
	}
}
