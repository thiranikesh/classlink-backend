package me.thirannikesh.classlink.dto.response.notification;

/** SMS parts used this month. The warning starts at 80% of the limit (SMS-9). */
public record SmsUsageResponse(long used, int limit, Level level) {

	public enum Level {
		OK, NEAR_LIMIT, LIMIT_REACHED
	}

	public static SmsUsageResponse of(long used, int limit) {
		Level level = used >= limit ? Level.LIMIT_REACHED : used * 100 >= limit * 80L ? Level.NEAR_LIMIT : Level.OK;
		return new SmsUsageResponse(used, limit, level);
	}
}
