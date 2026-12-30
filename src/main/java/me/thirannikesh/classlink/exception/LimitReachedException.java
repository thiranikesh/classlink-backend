package me.thirannikesh.classlink.exception;

import java.time.Duration;

import org.springframework.http.HttpStatus;

import lombok.Getter;

@Getter
public class LimitReachedException extends ClassLinkException {

	private final Duration retryAfter;

	public LimitReachedException(String code, String message, Duration retryAfter) {
		super(HttpStatus.TOO_MANY_REQUESTS, code, message);
		this.retryAfter = retryAfter;
	}
}
