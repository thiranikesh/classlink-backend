package me.thirannikesh.classlink.dto.response.fee;

import java.math.BigDecimal;
import java.time.Instant;

import me.thirannikesh.classlink.entity.fee.PaymentMethod;

public record PaymentResponse(long id, int receiptNo, String studentNo, String studentName, BigDecimal amount,
		PaymentMethod method, String receivedBy, Instant receivedAt, boolean voided) {
}
