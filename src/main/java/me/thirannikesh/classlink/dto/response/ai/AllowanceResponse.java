package me.thirannikesh.classlink.dto.response.ai;

/** Whether the student may ask, and how many questions are left today. */
public record AllowanceResponse(boolean enabled, int limit, int left) {
}
