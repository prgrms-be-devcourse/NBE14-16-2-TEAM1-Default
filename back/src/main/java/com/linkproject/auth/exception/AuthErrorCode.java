package com.linkproject.auth.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 인증 에러 코드 (15~19번대). 기능 명세 6-5 기준이며, 토큰 재발급 코드는 #28에서 추가한다.
 */
public enum AuthErrorCode implements ErrorCode {

	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, 40115, "이메일 또는 비밀번호가 올바르지 않습니다."),
	USER_SUSPENDED(HttpStatus.FORBIDDEN, 40315, "정지된 회원입니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	AuthErrorCode(HttpStatus httpStatus, int code, String message) {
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
