package com.linkproject.link.exception;

import org.springframework.http.HttpStatus;

import com.linkproject.global.error.ErrorCode;

/**
 * 링크 에러 코드 (30~39번대). API 명세(공통 / 링크) 기준.
 */
public enum LinkErrorCode implements ErrorCode {

	INVALID_URL(HttpStatus.BAD_REQUEST, 40030, "올바른 URL이 아닙니다."),
	BULK_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, 40031, "한 번에 처리할 수 있는 링크는 최대 50개입니다."),
	LINK_NOT_FOUND(HttpStatus.NOT_FOUND, 40430, "링크를 찾을 수 없습니다."),
	LINK_LIMIT_EXCEEDED(HttpStatus.CONFLICT, 40932, "서랍에 담을 수 있는 링크 수를 넘었습니다.");

	private final HttpStatus httpStatus;
	private final int code;
	private final String message;

	LinkErrorCode(HttpStatus httpStatus, int code, String message) {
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
