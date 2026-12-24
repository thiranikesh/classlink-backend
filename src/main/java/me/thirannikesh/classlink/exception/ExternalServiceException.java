package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

public class ExternalServiceException extends ClassLinkException {

	public ExternalServiceException(String code, String message) {
		super(HttpStatus.SERVICE_UNAVAILABLE, code, message);
	}
}
