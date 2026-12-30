package me.thirannikesh.classlink.dto.response.fee;

import java.math.BigDecimal;

/** The totals of one month, counted for the month the fees are for. */
public record FeeSummaryResponse(BigDecimal billed, BigDecimal collected, BigDecimal waived, BigDecimal outstanding) {
}
