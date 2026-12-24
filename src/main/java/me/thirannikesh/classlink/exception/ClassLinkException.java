package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Base of all expected errors. The frontend translates the code; the message is a fallback. */
@Getter
public abstract class ClassLinkException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	protected ClassLinkException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}
}
