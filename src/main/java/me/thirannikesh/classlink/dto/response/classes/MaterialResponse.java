package me.thirannikesh.classlink.dto.response.classes;

import java.time.Instant;

import me.thirannikesh.classlink.entity.classes.MaterialType;

/** Files have a name and a size, and links have only the link. */
public record MaterialResponse(long id, long version, String title, String topic, String description,
		MaterialType type, String fileName, Long fileSize, String link, Instant createdAt) {
}
