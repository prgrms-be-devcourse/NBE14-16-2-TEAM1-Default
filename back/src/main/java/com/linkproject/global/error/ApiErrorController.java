package com.linkproject.global.error;

import java.util.List;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Hidden
@RestController
public class ApiErrorController implements ErrorController {

	@RequestMapping("/error")
	public ResponseEntity<ApiResponse<Object>> handleError(HttpServletRequest request) {
		ErrorCode errorCode = toErrorCode(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE));
		if (errorCode == CommonErrorCode.INTERNAL_ERROR) {
			log.error("처리하지 못한 예외 ({})", request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI),
				(Throwable)request.getAttribute(RequestDispatcher.ERROR_EXCEPTION));
		}
		Object content = errorCode == CommonErrorCode.INVALID_INPUT ? new FieldErrorsContent(List.of()) : null;
		return ResponseEntity.status(errorCode.getHttpStatus())
			.contentType(MediaType.APPLICATION_JSON)
			.body(ApiResponse.fail(errorCode, content));
	}

	static ErrorCode toErrorCode(Object statusCode) {
		if (!(statusCode instanceof Integer status)) {
			return CommonErrorCode.NOT_FOUND;
		}
		return switch (status) {
			case 400 -> CommonErrorCode.INVALID_INPUT;
			case 401 -> CommonErrorCode.UNAUTHORIZED;
			case 403 -> CommonErrorCode.FORBIDDEN;
			case 404 -> CommonErrorCode.NOT_FOUND;
			case 405 -> CommonErrorCode.METHOD_NOT_ALLOWED;
			case 415 -> CommonErrorCode.UNSUPPORTED_MEDIA_TYPE;
			default -> status < 500 ? CommonErrorCode.INVALID_INPUT : CommonErrorCode.INTERNAL_ERROR;
		};
	}
}
