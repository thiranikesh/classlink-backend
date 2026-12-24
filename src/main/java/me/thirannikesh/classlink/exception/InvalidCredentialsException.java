package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ClassLinkException {

	public InvalidCredentialsException() {
		this("INVALID_CREDENTIALS", "The login details are not correct");
	}

	public InvalidCredentialsException(String code, String message) {
		super(HttpStatus.UNAUTHORIZED, code, message);
	}
}
