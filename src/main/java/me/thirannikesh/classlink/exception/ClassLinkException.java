package me.thirannikesh.classlink.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Base of all expected errors. The frontend translates the code; the message is a fallback. */
@Getter
public abstract class ClassLinkException extends RuntimeException {

	private final HttpStatus status;
	private final String code;
	/** Values the frontend puts into the translated text, such as the name of a clashing class. */
	private final Map<String, Object> details;

	protected ClassLinkException(HttpStatus status, String code, String message) {
		this(status, code, message, Map.of());
	}

	protected ClassLinkException(HttpStatus status, String code, String message, Map<String, Object> details) {
		super(message);
		this.status = status;
		this.code = code;
		this.details = details;
	}
}
