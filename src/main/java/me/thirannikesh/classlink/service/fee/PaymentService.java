package me.thirannikesh.classlink.service.fee;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.fee.PaymentRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.PaymentResponse;
import me.thirannikesh.classlink.dto.response.fee.ReceiptResponse;
import me.thirannikesh.classlink.security.CurrentUser;

public interface PaymentService {

	ReceiptResponse record(CurrentUser user, PaymentRequest request);

	ReceiptResponse voidPayment(CurrentUser user, long id, String reason);

	PageResponse<PaymentResponse> search(Long studentId, String search, Pageable pageable);

	ReceiptResponse getReceipt(long id);

	/** A parent also gives the child. */
	PageResponse<PaymentResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable);

	ReceiptResponse getOwnReceipt(CurrentUser user, long id);
}
