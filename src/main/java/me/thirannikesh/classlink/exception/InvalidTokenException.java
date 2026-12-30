package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

public class InvalidTokenException extends ClassLinkException {

	public InvalidTokenException() {
		super(HttpStatus.UNAUTHORIZED, "TOKEN_INVALID", "Please log in again");
	}
}
