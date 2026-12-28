package com.linkproject.global.error;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestValueException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.linkproject.global.error.FieldErrorsContent.FieldErrorItem;
import com.linkproject.global.response.ApiResponse;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.exc.MismatchedInputException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResponse<Object>> handleBusiness(BusinessException exception) {
		return respond(exception.getErrorCode(), exception.getMessage(), exception.getContent());
	}

	@ExceptionHandler(BindException.class)
	public ResponseEntity<ApiResponse<Object>> handleBind(BindException exception) {
		boolean bindingFailure = exception.getBindingResult().getFieldErrors().stream()
			.anyMatch(FieldError::isBindingFailure);
		if (bindingFailure) {
			return respond(CommonErrorCode.INVALID_TYPE, null);
		}
		List<FieldErrorItem> items = exception.getBindingResult().getAllErrors().stream()
			.map(error -> toItem(error, error.getObjectName()))
			.toList();
		return invalidInput(items);
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ApiResponse<Object>> handleMethodValidation(HandlerMethodValidationException exception) {
		if (exception.isForReturnValue()) {
			return handleUnexpected(exception);
		}
		List<FieldErrorItem> items = new ArrayList<>();
		for (ParameterValidationResult result : exception.getParameterValidationResults()) {
			String parameterName = result.getMethodParameter().getParameterName();
			for (MessageSourceResolvable error : result.getResolvableErrors()) {
				items.add(toItem(error, parameterName));
			}
		}
		return invalidInput(items);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiResponse<Object>> handleConstraintViolation(ConstraintViolationException exception) {
		List<FieldErrorItem> items = exception.getConstraintViolations().stream()
			.map(violation -> new FieldErrorItem(fieldPath(violation), violation.getMessage()))
			.toList();
		return invalidInput(items);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiResponse<Object>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
		return respond(CommonErrorCode.INVALID_TYPE, null);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiResponse<Object>> handleNotReadable(HttpMessageNotReadableException exception) {
		MismatchedInputException mismatch = findCause(exception, MismatchedInputException.class);
		if (mismatch != null && !mismatch.getPath().isEmpty()) {
			return respond(CommonErrorCode.INVALID_TYPE, null);
		}
		return respond(CommonErrorCode.INVALID_JSON, null);
	}

	@ExceptionHandler(PropertyReferenceException.class)
	public ResponseEntity<ApiResponse<Object>> handlePropertyReference(PropertyReferenceException exception) {
		return invalidInput(List.of(new FieldErrorItem("sort", "정렬할 수 없는 값입니다.")));
	}

	@ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
	public ResponseEntity<Void> handleNotAcceptable(HttpMediaTypeNotAcceptableException exception) {
		return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
	}

	@ExceptionHandler({MissingRequestValueException.class, MissingServletRequestPartException.class})
	public ResponseEntity<ApiResponse<Object>> handleMissingValue(Exception exception) {
		return respond(CommonErrorCode.MISSING_PARAMETER, null);
	}

	@ExceptionHandler(MissingPathVariableException.class)
	public ResponseEntity<ApiResponse<Object>> handleMissingPathVariable(MissingPathVariableException exception) {
		return handleUnexpected(exception);
	}

	@ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
	public ResponseEntity<ApiResponse<Object>> handleNotFound(Exception exception) {
		return respond(CommonErrorCode.NOT_FOUND, null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiResponse<Object>> handleMethodNotAllowed(
		HttpRequestMethodNotSupportedException exception) {
		return respond(CommonErrorCode.METHOD_NOT_ALLOWED, null);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiResponse<Object>> handleMediaType(HttpMediaTypeNotSupportedException exception) {
		return respond(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE, null);
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiResponse<Object>> handleAccessDenied(AccessDeniedException exception) {
		return respond(CommonErrorCode.FORBIDDEN, null);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Object>> handleUnexpected(Exception exception) {
		log.error("처리하지 못한 예외", exception);
		return respond(CommonErrorCode.INTERNAL_ERROR, null);
	}

	private static ResponseEntity<ApiResponse<Object>> invalidInput(List<FieldErrorItem> items) {
		return respond(CommonErrorCode.INVALID_INPUT, new FieldErrorsContent(items));
	}

	private static ResponseEntity<ApiResponse<Object>> respond(ErrorCode errorCode, Object content) {
		return respond(errorCode, errorCode.getMessage(), content);
	}

	private static ResponseEntity<ApiResponse<Object>> respond(ErrorCode errorCode, String message, Object content) {
		return ResponseEntity.status(errorCode.getHttpStatus())
			.contentType(MediaType.APPLICATION_JSON)
			.body(ApiResponse.fail(errorCode, message, content));
	}

	private static FieldErrorItem toItem(MessageSourceResolvable error, String defaultField) {
		String field = error instanceof FieldError fieldError ? fieldError.getField() : defaultField;
		return new FieldErrorItem(field, error.getDefaultMessage());
	}

	private static String fieldPath(ConstraintViolation<?> violation) {
		List<Path.Node> nodes = new ArrayList<>();
		violation.getPropertyPath().forEach(nodes::add);
		int skip = 0;
		Iterator<Path.Node> iterator = nodes.iterator();
		if (iterator.hasNext() && iterator.next().getKind() == ElementKind.METHOD) {
			skip++;
			if (iterator.hasNext() && iterator.next().getKind() == ElementKind.PARAMETER
				&& iterator.hasNext() && iterator.next().getKind() == ElementKind.PROPERTY) {
				skip++;
			}
		}
		String path = violation.getPropertyPath().toString();
		for (int i = 0; i < skip; i++) {
			path = path.substring(nodes.get(i).getName().length() + 1);
		}
		return path;
	}

	private static <T extends Throwable> T findCause(Throwable throwable, Class<T> type) {
		for (Throwable cause = throwable.getCause(); cause != null; cause = cause.getCause()) {
			if (type.isInstance(cause)) {
				return type.cast(cause);
			}
		}
		return null;
	}
}
