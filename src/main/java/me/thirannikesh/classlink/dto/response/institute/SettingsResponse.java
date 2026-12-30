package me.thirannikesh.classlink.dto.response.institute;

import java.util.List;

import me.thirannikesh.classlink.entity.institute.JoinFeeRule;

public record SettingsResponse(long version, String code, String name, String address, String contactPhone,
		String receiptFooter, boolean hasLogo, JoinFeeRule joinFeeRule, int dueDay, int lateAfterMin, int absentAfterMin,
		boolean showRank, int attendanceAlertRate, boolean studentAiEnabled, int studentAiDailyLimit,
		boolean paymentSmsEnabled, boolean arrivalSmsEnabled, boolean departureSmsEnabled,
		boolean absenceSmsEnabled, boolean latePaymentSmsEnabled, boolean feeLockEnabled, int feeLockDays,
		boolean absenceLockEnabled, int absenceLockCount, List<Grade> grades) {

	public record Grade(String grade, int minPercentage) {
	}
}
