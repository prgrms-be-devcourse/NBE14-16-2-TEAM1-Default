package com.linkproject.member.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 회원 에러 코드 (10~14번대). API 명세의 에러 코드 기준이며, 나머지 코드는 해당 기능의 이슈에서 추가한다.
 */
public enum MemberErrorCode implements ErrorCode {

	DUPLICATE_EMAIL(HttpStatus.CONFLICT, 40910, "이미 사용 중인 이메일입니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	MemberErrorCode(HttpStatus httpStatus, int code, String message) {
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
