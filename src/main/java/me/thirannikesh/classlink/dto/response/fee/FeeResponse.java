package me.thirannikesh.classlink.dto.response.fee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import me.thirannikesh.classlink.entity.fee.FeeStatus;

public record FeeResponse(long id, long studentId, String studentNo, String studentName, long classId, String className,
		YearMonth month, BigDecimal amount, BigDecimal paid, BigDecimal waived, BigDecimal balance, LocalDate dueDate,
		FeeStatus status) {
}
