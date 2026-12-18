package com.linkproject.global.error;

import org.springframework.http.HttpStatus;

/**
 * 공통 에러 코드 (00~09번대). 팀 API 명세 "1-4. 공통 에러 코드" 확정값.
 * 401·403(UNAUTHORIZED, TOKEN_EXPIRED, INVALID_TOKEN, FORBIDDEN)은 Security 필터에서 사용한다.
 */
public enum CommonErrorCode implements ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, 40000, "입력값이 올바르지 않습니다."),
	INVALID_TYPE(HttpStatus.BAD_REQUEST, 40001, "요청 값의 타입이 올바르지 않습니다."),
	MISSING_PARAMETER(HttpStatus.BAD_REQUEST, 40002, "필수 요청 값이 없습니다."),
	INVALID_JSON(HttpStatus.BAD_REQUEST, 40003, "요청 본문을 읽을 수 없습니다."),

	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, 40100, "로그인이 필요합니다."),
	TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, 40101, "토큰이 만료되었습니다."),
	INVALID_TOKEN(HttpStatus.UNAUTHORIZED, 40102, "유효하지 않은 토큰입니다."),

	FORBIDDEN(HttpStatus.FORBIDDEN, 40300, "접근 권한이 없습니다."),

	NOT_FOUND(HttpStatus.NOT_FOUND, 40400, "요청한 주소를 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, 40500, "지원하지 않는 요청 방식입니다."),
	UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, 41500, "지원하지 않는 형식입니다."),

	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 50000, "서버 오류가 발생했습니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	CommonErrorCode(HttpStatus httpStatus, int code, String message) {
		this.httpStatus = httpStatus;
		this.code = code;
		this.message = message;
	}

	@Override
	public HttpStatus getHttpStatus() {
		return httpStatus;
	}

	@Override
	public int getCode() {
		return code;
	}

	@Override
	public String getMessage() {
		return message;
	}
}
