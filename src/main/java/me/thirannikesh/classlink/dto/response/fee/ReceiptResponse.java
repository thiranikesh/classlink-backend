package me.thirannikesh.classlink.dto.response.fee;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Everything printed on a receipt. Only staff see why a payment was voided. */
public record ReceiptResponse(PaymentResponse payment, String reference, String voidReason, List<Item> items,
		String instituteName, String instituteAddress, String institutePhone, String footer, boolean hasLogo) {

	public record Item(String className, YearMonth month, BigDecimal amount) {
	}
}
