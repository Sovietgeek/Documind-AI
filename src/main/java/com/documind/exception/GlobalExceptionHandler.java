package com.documind.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converts application and framework failures into consistent RFC 9457 responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	public ProblemDetail handleApiException(ApiException exception) {
		if (exception.getStatus().is5xxServerError()) {
			log.error("Request failed [{}] ({})", exception.getCode(), exception.getClass().getSimpleName());
		}
		else {
			log.debug("Request rejected [{}]", exception.getCode());
		}
		ProblemDetail problem = problem(exception.getStatus(), exception.getCode(), exception.getMessage());
		exception.getProperties().forEach(problem::setProperty);
		return problem;
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ProblemDetail handleMissingParameter(MissingServletRequestParameterException exception) {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
				"The '" + exception.getParameterName() + "' parameter is required.");
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
				"The '" + exception.getName() + "' parameter has an invalid value.");
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException exception) {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
				"The request body is missing or malformed.");
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException exception) {
		return problem(HttpStatus.CONTENT_TOO_LARGE, ApiErrorCode.FILE_TOO_LARGE,
				"The uploaded file is too large.");
	}

	@ExceptionHandler(MissingServletRequestPartException.class)
	public ProblemDetail handleMissingPart(MissingServletRequestPartException exception) {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.MISSING_FILE,
				"The multipart field 'file' is required.");
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ProblemDetail handleNoResource(NoResourceFoundException exception) {
		return problem(HttpStatus.NOT_FOUND, ApiErrorCode.NOT_FOUND,
				"The requested resource was not found.");
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ProblemDetail handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception) {
		return problem(HttpStatus.METHOD_NOT_ALLOWED, ApiErrorCode.METHOD_NOT_ALLOWED,
				"The HTTP method is not supported for this endpoint.");
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ProblemDetail handleMediaType(HttpMediaTypeNotSupportedException exception) {
		return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ApiErrorCode.UNSUPPORTED_MEDIA_TYPE,
				"The request media type is not supported for this endpoint.");
	}

	@ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
	public ProblemDetail handleInvalidForm() {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST, "Invalid form fields.");
	}

	@ExceptionHandler(MultipartException.class)
	public ProblemDetail handleMalformedMultipart() {
		return problem(HttpStatus.BAD_REQUEST, ApiErrorCode.INVALID_REQUEST,
				"The upload could not be read. Select the PDF again.");
	}

	@ExceptionHandler(TransientDataAccessException.class)
	public ProblemDetail handleDatabaseBusy() {
		return problem(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.PROCESSING_BUSY,
				"The service is temporarily busy. Please try again shortly.");
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception exception) {
		// Exception messages can contain submitted text, provider details or SQL parameters.
		log.error("Unhandled request failure ({})", exception.getClass().getName());
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.INTERNAL_ERROR,
				"An unexpected error occurred.");
	}

	private ProblemDetail problem(HttpStatus status, ApiErrorCode code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(status.getReasonPhrase());
		problem.setProperty("code", code.name());
		return problem;
	}
}
