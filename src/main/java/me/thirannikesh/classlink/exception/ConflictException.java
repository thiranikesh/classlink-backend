package me.thirannikesh.classlink.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

public class ConflictException extends ClassLinkException {

	public ConflictException(String code, String message) {
		super(HttpStatus.CONFLICT, code, message);
	}

	public ConflictException(String code, String message, Map<String, Object> details) {
		super(HttpStatus.CONFLICT, code, message, details);
	}
}
