package com.linkproject.auth.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 인증 에러 코드 (15~19번대). API 명세의 에러 코드 기준.
 */
public enum AuthErrorCode implements ErrorCode {

	SOCIAL_EMAIL_REQUIRED(HttpStatus.BAD_REQUEST, 40019, "소셜 서비스에서 이메일을 받지 못했습니다."),
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, 40115, "이메일 또는 비밀번호가 올바르지 않습니다."),
	INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, 40116, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
	REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED, 40117, "이미 사용된 토큰입니다. 보안을 위해 모든 기기에서 로그아웃했습니다."),
	SOCIAL_AUTH_FAILED(HttpStatus.UNAUTHORIZED, 40118, "소셜 로그인에 실패했습니다. 다시 시도해 주세요."),
	USER_SUSPENDED(HttpStatus.FORBIDDEN, 40315, "정지된 회원입니다."),
	WITHDRAWAL_PENDING(HttpStatus.FORBIDDEN, 40316, "탈퇴 유예 중인 회원입니다.");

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
