package me.thirannikesh.classlink.dto.response.classes;

import java.time.LocalDateTime;

import me.thirannikesh.classlink.entity.classes.SessionStatus;

/** Times are local times in Sri Lanka, without a zone. */
public record SessionResponse(long id, LocalDateTime startsAt, LocalDateTime endsAt, String hallName,
		SessionStatus status) {
}
