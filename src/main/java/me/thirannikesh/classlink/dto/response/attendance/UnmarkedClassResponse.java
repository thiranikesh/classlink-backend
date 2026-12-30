package me.thirannikesh.classlink.dto.response.attendance;

import java.time.LocalDateTime;

/** A class to which nobody was marked, so attendance was probably not taken (ATT-8). */
public record UnmarkedClassResponse(long sessionId, String className, LocalDateTime startsAt) {
}
