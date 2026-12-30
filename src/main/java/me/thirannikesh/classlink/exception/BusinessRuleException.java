package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends ClassLinkException {

	public BusinessRuleException(String code, String message) {
		super(HttpStatus.BAD_REQUEST, code, message);
	}
}
