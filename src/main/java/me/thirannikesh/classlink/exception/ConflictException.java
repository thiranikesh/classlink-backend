package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ClassLinkException {

	public ConflictException(String code, String message) {
		super(HttpStatus.CONFLICT, code, message);
	}
}
