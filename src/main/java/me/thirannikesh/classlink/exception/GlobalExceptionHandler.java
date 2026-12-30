package me.thirannikesh.classlink.exception;

import java.util.List;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every error into the same RFC 9457 response, with a code and a reference number. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	public record FieldProblem(String field, String code, String message) {
	}

	@ExceptionHandler(ClassLinkException.class)
	ResponseEntity<Object> handleExpected(ClassLinkException ex) {
		ProblemDetail problem = problem(ex.getStatus(), ex.getCode(), ex.getMessage());
		if (!ex.getDetails().isEmpty()) {
			problem.setProperty("details", ex.getDetails());
		}
		return ResponseEntity.status(ex.getStatus()).body(problem);
	}

	@ExceptionHandler(LimitReachedException.class)
	ResponseEntity<Object> handleLimitReached(LimitReachedException ex) {
		return ResponseEntity.status(ex.getStatus())
				.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfter().toSeconds()))
				.body(problem(ex.getStatus(), ex.getCode(), ex.getMessage()));
	}

	/** Services check for duplicates first, so this happens only when two people save at once. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ResponseEntity<Object> handleDatabaseRule(DataIntegrityViolationException ex) {
		if (!(ex.getCause() instanceof ConstraintViolationException)) {
			// For example a value too long for its column, which is a bug and not a conflict.
			return handleUnexpected(ex);
		}
		log.warn("The database refused a change", ex);
		return respond(HttpStatus.CONFLICT, "NOT_SAVED", "This conflicts with a record that already exists");
	}

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<Object> handleNotLoggedIn(AuthenticationException ex) {
		return respond(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "Please log in");
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
		return respond(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "You do not have permission to do this");
	}

	/** Includes two changes that waited for each other, of which the database cancelled one. */
	@ExceptionHandler(ConcurrencyFailureException.class)
	ResponseEntity<Object> handleChangedByOther(ConcurrencyFailureException ex) {
		return respond(HttpStatus.CONFLICT, "RECORD_CHANGED",
				"Someone else changed this record. Reload it and try again");
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception ex) {
		ProblemDetail problem = problem(HttpStatus.INTERNAL_SERVER_ERROR, "UNEXPECTED_ERROR",
				"Something went wrong");
		log.error("Unexpected error, reference {}", problem.getProperties().get("reference"), ex);
		return ResponseEntity.internalServerError().body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldProblem> fields = ex.getBindingResult().getFieldErrors().stream()
				.map(error -> new FieldProblem(error.getField(), error.getCode(), error.getDefaultMessage()))
				.toList();
		ProblemDetail problem = problem(status, "VALIDATION_FAILED", "Some details are not valid");
		problem.setProperty("fields", fields);
		return ResponseEntity.status(status).body(problem);
	}

	/** Other errors found by Spring itself, such as unreadable JSON or an unsupported method. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		HttpStatus known = HttpStatus.resolve(status.value());
		if (status.value() == 413) {
			return ResponseEntity.status(status).headers(headers)
					.body(problem(status, "FILE_TOO_LARGE", "The file is too large"));
		}
		String code = known != null ? known.name() : "REQUEST_FAILED";
		return ResponseEntity.status(status).headers(headers)
				.body(problem(status, code, "The request could not be processed"));
	}

	private static ResponseEntity<Object> respond(HttpStatus status, String code, String message) {
		return ResponseEntity.status(status).body(problem(status, code, message));
	}

	private static ProblemDetail problem(HttpStatusCode status, String code, String message) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
		problem.setProperty("code", code);
		problem.setProperty("reference", UUID.randomUUID().toString().substring(0, 8));
		return problem;
	}
}
