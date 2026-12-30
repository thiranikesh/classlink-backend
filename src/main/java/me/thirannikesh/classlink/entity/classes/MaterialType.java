package me.thirannikesh.classlink.entity.classes;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Links have no file, so they have no extension or content type. */
@Getter
@RequiredArgsConstructor
public enum MaterialType {
	PDF("pdf", "application/pdf"),
	DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
	PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
	PNG("png", "image/png"),
	JPG("jpg", "image/jpeg"),
	LINK(null, null);

	private final String extension;
	private final String contentType;
}
