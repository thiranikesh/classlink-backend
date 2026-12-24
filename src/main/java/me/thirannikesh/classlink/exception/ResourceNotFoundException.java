package me.thirannikesh.classlink.exception;

import org.springframework.http.HttpStatus;

/** Used both when a record does not exist and when it is not the user's to see (TEN-6). */
public class ResourceNotFoundException extends ClassLinkException {

	public ResourceNotFoundException(String code, String message) {
		super(HttpStatus.NOT_FOUND, code, message);
	}
}
